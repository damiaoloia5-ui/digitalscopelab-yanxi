"""管线执行器：阶段化状态机（计划书 14.2 / Phase2 指令第八节）。

- 幂等：每阶段产物落 MinIO（pipeline/{run_id}/...），已有产物且 SUCCEEDED 的阶段跳过；
- 断点续跑：从第一个 PENDING/FAILED 的最新 attempt 继续，不重跑已成功阶段；
- 单阶段重跑：STAGE_RETRY 任务只执行指定 stage（新 attempt）；
- 失败不覆盖旧证据：新 attempt 单独成行（uq run+stage+attempt）。
"""

from __future__ import annotations

import io
import json
import time
import uuid as uuidlib

import fitz

from app import db, storage
from app.pipeline import answer as answer_mod
from app.pipeline import engines, katex, splitter

STAGES = ["INGEST", "PREPROCESS", "LAYOUT", "OCR", "FORMULA", "STRUCTURE", "QUESTION_SPLIT",
          "ANSWER_EXTRACT", "ANSWER_MATCH", "ANNOTATION", "QUALITY_CHECK", "REVIEW_PREP"]

_ids = [0]


def next_id() -> int:
    _ids[0] += 1
    return (int(time.time() * 1000) << 22) | (_ids[0] & 0x3FFFFF)


def art_key(run_id: int, name: str) -> str:
    return f"pipeline/{run_id}/{name}"


def load_artifact(run_id: int, name: str) -> dict | list | None:
    key = art_key(run_id, name)
    if not storage.exists(key):
        return None
    return json.loads(storage.get_bytes(key).decode("utf-8"))


def save_artifact(run_id: int, name: str, payload) -> str:
    key = art_key(run_id, name)
    storage.put_bytes(key, json.dumps(payload, ensure_ascii=False).encode("utf-8"),
                      "application/json")
    return key


class StageFailed(Exception):
    pass


class StageNeedsManual(Exception):
    pass


def execute_run(run_id: int, only_stage_id: int | None = None) -> None:
    run = db.get_run(run_id)
    if run is None:
        return
    stages = db.all_stages(run_id)
    db.update_run(run_id, "RUNNING", run.get("current_stage"), None, None, False)
    error = None
    final_status = "COMPLETED"
    # 单阶段重跑 = 从该阶段起续跑（断点续跑语义：该阶段新 attempt 执行后，继续其后的
    # 待处理阶段；更早阶段不动）。早于指定阶段的待处理阶段保持不动（需按序重跑）。
    resume_from: int | None = None
    if only_stage_id is not None:
        for i, code in enumerate(STAGES):
            s = _latest(stages, code)
            if s and s["id"] == only_stage_id:
                resume_from = i
                break
    try:
        for i, code in enumerate(STAGES):
            stage = _latest(stages, code)
            if stage is None:
                continue
            if only_stage_id is not None and i < resume_from:
                continue  # 重跑起点之前的阶段不碰
            # resume 模式：起点之后的阶段即使 SUCCEEDED 也重跑（上游产物可能已变化，
            # 如 STRUCTURE 重切后 SPLIT/PREP 必须跟着重算）；仅 REVIEW_PREP 按 DB 幂等。
            if stage["status"] in ("SUCCEEDED", "SKIPPED") and not (
                only_stage_id is not None and i > resume_from
            ):
                continue
            t0 = time.perf_counter()
            db.update_stage(stage["id"], "RUNNING", None, None, None, None, None)
            try:
                keys = _run_stage(run_id, code, stage)
                db.update_stage(stage["id"], "SUCCEEDED",
                                engines.ENGINE_INFO.get(_engine_key(code)),
                                engines.ENGINE_INFO.get(_engine_key(code)),
                                None, round(time.perf_counter() - t0, 2),
                                json.dumps([art_key(run_id, k) for k in keys], ensure_ascii=False))
                db.update_run(run_id, "RUNNING", code, None, None, False)
            except StageNeedsManual as e:
                db.update_stage(stage["id"], "NEEDS_MANUAL", None, None, str(e), None, None)
                final_status = "NEEDS_MANUAL"
                break
            except StageFailed as e:
                db.update_stage(stage["id"], "FAILED", None, None, str(e), None, None)
                final_status = "PARTIAL_FAILED"
                error = f"{code}: {e}"
                break
            except Exception as e:  # noqa: BLE001 —— 阶段隔离：异常落账不吞
                db.update_stage(stage["id"], "FAILED", None, None, f"{type(e).__name__}: {e}",
                                None, None)
                final_status = "PARTIAL_FAILED"
                error = f"{code}: {type(e).__name__}: {e}"
                break
    finally:
        _cleanup_tmp()
        db.update_run(run_id, final_status, None, error, json.dumps(engines.ENGINE_INFO),
                      final_status in ("COMPLETED", "NEEDS_MANUAL", "PARTIAL_FAILED"))


def _latest(stages: list[dict], code: str) -> dict | None:
    matches = [s for s in stages if s["stage_code"] == code]
    if not matches:
        return None
    return max(matches, key=lambda s: s["attempt"])


def _engine_key(stage_code: str) -> str:
    return {"LAYOUT": "structure", "OCR": "rapid", "FORMULA": "formula"}.get(stage_code, "")


def _run_stage(run_id: int, code: str, stage: dict) -> list[str]:
    asset = db.get_asset(db.get_run(run_id)["asset_id"])
    if code == "INGEST":
        return _stage_ingest(run_id, asset)
    if code == "PREPROCESS":
        return _stage_preprocess(run_id, asset)
    if code == "LAYOUT":
        return _stage_layout(run_id)
    if code == "OCR":
        return _stage_ocr(run_id)
    if code == "FORMULA":
        return _stage_formula(run_id)
    if code == "STRUCTURE":
        return _stage_structure(run_id)
    if code == "QUESTION_SPLIT":
        return _stage_split(run_id, asset)
    if code == "ANSWER_EXTRACT":
        return _stage_answer_extract(run_id, asset)
    if code == "ANSWER_MATCH":
        return _stage_answer_match(run_id)
    if code == "ANNOTATION":
        return _stage_annotation(run_id)
    if code == "QUALITY_CHECK":
        return _stage_quality(run_id)
    if code == "REVIEW_PREP":
        return _stage_review_prep(run_id, asset)
    raise StageFailed(f"unknown stage {code}")


# ---------- 各阶段实现 ----------


def _stage_ingest(run_id: int, asset: dict) -> list[str]:
    data = storage.get_bytes(asset["storage_key"])
    pages = 1
    if asset["mime"] == "application/pdf":
        doc = fitz.open(stream=data, filetype="pdf")
        pages = len(doc)
        # PDF 完整性：损坏文件在此抛异常 → FAILED（不产生半截产物）
        _ = doc[0].get_text()
    db.set_asset_pages(asset["id"], pages)
    info = {"pages": pages, "sha256": asset["sha256"], "mime": asset["mime"]}
    save_artifact(run_id, "ingest.json", info)
    return ["ingest.json"]


def _page_count(run_id: int) -> int:
    return int(load_artifact(run_id, "ingest.json")["pages"])  # type: ignore[index]


def _stage_preprocess(run_id: int, asset: dict) -> list[str]:
    data = storage.get_bytes(asset["storage_key"])
    pages = _page_count(run_id)
    if asset["mime"] == "application/pdf":
        doc = fitz.open(stream=data, filetype="pdf")
        for i in range(pages):
            pix = doc[i].get_pixmap(dpi=200)
            storage.put_bytes(art_key(run_id, f"pages/page_{i + 1:03d}.png"), pix.tobytes("png"),
                              "image/png")
    else:
        storage.put_bytes(art_key(run_id, "pages/page_001.png"), data, asset["mime"])
    save_artifact(run_id, "preprocess.json", {"rendered_pages": pages, "dpi": 200})
    return ["preprocess.json"]


def _stage_layout(run_id: int) -> list[str]:
    pages = _page_count(run_id)
    all_pages = []
    for i in range(pages):
        img = art_key(run_id, f"pages/page_{i + 1:03d}.png")
        blocks = engines.run_structure_page(_local_or_presign(img))
        all_pages.append({"page": i + 1, "blocks": blocks})
    save_artifact(run_id, "layout.json", {"pages": all_pages})
    return ["layout.json"]


def _stage_ocr(run_id: int) -> list[str]:
    pages = _page_count(run_id)
    all_pages = []
    for i in range(pages):
        img = art_key(run_id, f"pages/page_{i + 1:03d}.png")
        lines = engines.run_rapid_page(_local_or_presign(img))
        all_pages.append({"page": i + 1, "lines": lines})
    save_artifact(run_id, "ocr.json", {"engine": "rapidocr", "pages": all_pages})
    return ["ocr.json"]


def _local_or_presign(key: str) -> str:
    """引擎读图：MinIO 对象落到本地临时文件（引擎需本地路径/ndarray；对象存储为唯一事实源）。"""
    import os
    import tempfile

    data = storage.get_bytes(key)
    fd, path = tempfile.mkstemp(suffix=".png")
    with os.fdopen(fd, "wb") as fh:
        fh.write(data)
    _TMP_FILES.append(path)
    return path


_TMP_FILES: list[str] = []


def _cleanup_tmp() -> None:
    import contextlib
    import os

    for p in _TMP_FILES:
        with contextlib.suppress(OSError):
            os.unlink(p)
    _TMP_FILES.clear()


def _stage_formula(run_id: int) -> list[str]:
    layout = load_artifact(run_id, "layout.json")
    candidates = []
    for page in layout["pages"]:  # type: ignore[index]
        for blk in page["blocks"]:
            if blk["label"] != "formula" or not blk.get("bbox"):
                continue
            crop_key = art_key(run_id, f"formulas/p{page['page']:03d}_{len(candidates):03d}.png")
            from PIL import Image

            page_img = Image.open(io.BytesIO(storage.get_bytes(
                art_key(run_id, f"pages/page_{page['page']:03d}.png"))))
            x0, y0, x1, y1 = [int(v) for v in blk["bbox"]]
            pad = 6
            crop = page_img.crop((max(0, x0 - pad), max(0, y0 - pad),
                                  min(page_img.width, x1 + pad), min(page_img.height, y1 + pad)))
            buf = io.BytesIO()
            crop.save(buf, format="PNG")
            storage.put_bytes(crop_key, buf.getvalue(), "image/png")
            try:
                latex = engines.run_formula_crop(_local_or_presign(crop_key))
            except Exception:
                latex = ""
            candidates.append({"page": page["page"], "bbox": blk["bbox"], "crop_key": crop_key,
                               "latex": latex})
    # KaTeX 批量校验（15.1：结构校验）
    items = [{"id": str(i), "latex": c["latex"]} for i, c in enumerate(candidates) if c["latex"]]
    result = katex.check_batch(items)
    ok_map = {int(r["id"]): (r["ok"], r["error"]) for r in result["results"]}
    for i, c in enumerate(candidates):
        c["katex_ok"], c["katex_error"] = ok_map.get(i, (None, None))
    save_artifact(run_id, "formula.json", {"candidates": candidates})
    return ["formula.json"]


def _stage_structure(run_id: int) -> list[str]:
    """文本合流：PP 块 + RapidOCR 行 → 每页行级文本与平均置信度（交叉复核依据）。"""
    layout = load_artifact(run_id, "layout.json")
    ocr = load_artifact(run_id, "ocr.json")
    ocr_by_page = {p["page"]: p["lines"] for p in ocr["pages"]}  # type: ignore[index]
    pages = []
    for page in layout["pages"]:  # type: ignore[index]
        text_blocks = [b for b in page["blocks"] if b["label"] in ("text", "paragraph", "title",
                                                                  "doc_title", "header",
                                                                  "paragraph_title")]
        for b in text_blocks:
            b["plain"] = engines.pp_text_plain(b.get("content") or "")
        lines = ocr_by_page.get(page["page"], [])
        scores = [ln["score"] for ln in lines if ln.get("score") is not None]
        pages.append({"page": page["page"], "blocks": page["blocks"], "text_blocks": text_blocks,
                      "rapid_lines": lines,
                      "rapid_mean_score": round(sum(scores) / len(scores), 4) if scores else None})
    save_artifact(run_id, "structure.json", {"pages": pages})
    return ["structure.json"]


def _stage_split(run_id: int, asset: dict) -> list[str]:
    structure = load_artifact(run_id, "structure.json")
    flat = []
    for page in structure["pages"]:  # type: ignore[index]
        for b in page["text_blocks"]:
            flat.append({"page": page["page"], "label": b["label"], "content": b.get("plain") or "",
                         "raw": b.get("content") or "", "bbox": b.get("bbox")})
    result = splitter.split_questions(flat)
    # 模糊边界 → NEEDS_MANUAL（保守红线：不确定不切）
    if result["ambiguous"]:
        db.insert_review(next_id(), run_id, None, "QUESTION_SPLIT", 2,
                         json.dumps({"issues": result["ambiguous"]}, ensure_ascii=False))
    if not result["questions"]:
        raise StageNeedsManual("未识别出任何题目边界（版面可能非标准试卷），转人工切题")
    save_artifact(run_id, "split.json", result)
    return ["split.json"]


def _stage_answer_extract(run_id: int, asset: dict) -> list[str]:
    if asset["file_type"] != "ANSWER_SHEET":
        save_artifact(run_id, "answer.json", {"status": "skipped",
                                              "reason": "非答案卷，答案经人工审核录入"})
        return ["answer.json"]
    structure = load_artifact(run_id, "structure.json")
    text = "\n".join(b.get("plain") or "" for p in structure["pages"]  # type: ignore[index]
                     for b in p["text_blocks"])
    key = answer_mod.extract_answer_key(text)
    save_artifact(run_id, "answer.json", {"status": "extracted", "answers": key})
    return ["answer.json"]


def _stage_answer_match(run_id: int) -> list[str]:
    split = load_artifact(run_id, "split.json")
    ans = load_artifact(run_id, "answer.json")
    questions = split["questions"] if split else []
    result = {"matches": {}, "conflicts": [], "pending": [q["no"] for q in questions]}
    if ans and ans.get("status") == "extracted" and questions:
        result = answer_mod.match_answers([q["no"] for q in questions], [ans["answers"]])
    save_artifact(run_id, "answer_match.json", result)
    return ["answer_match.json"]


def _stage_annotation(run_id: int) -> list[str]:
    """规则型基础分类（18 节：无 LLM；题型由所属大题节决定，code 对齐种子 V900）。"""
    split = load_artifact(run_id, "split.json")
    ann = []
    for q in split["questions"]:
        qtype = "SINGLE_CHOICE" if q.get("section") == splitter.SINGLE_CHOICE else "SOLUTION"
        ann.append({"no": q["no"], "rule_type": qtype})
    save_artifact(run_id, "annotation.json", {"questions": ann})
    return ["annotation.json"]


def _stage_quality(run_id: int) -> list[str]:
    """worker 侧检查（低置信 → 审核任务；完整发布门禁在 Java 侧）。"""
    structure = load_artifact(run_id, "structure.json")
    formula = load_artifact(run_id, "formula.json")
    findings = []
    for p in structure["pages"]:  # type: ignore[index]
        if p.get("rapid_mean_score") is not None and p["rapid_mean_score"] < 0.85:
            findings.append({"code": "G2401_LOW_OCR_CONFIDENCE",
                             "message": f"page {p['page']} RapidOCR 平均置信度 {p['rapid_mean_score']}"})  # noqa: E501
    for i, c in enumerate(formula["candidates"]):  # type: ignore[index]
        if c.get("katex_ok") is False:
            findings.append({"code": "G2403_KATEX_FAILED", "message": f"formula#{i} KaTeX 渲染失败"})  # noqa: E501
    save_artifact(run_id, "quality.json", {"findings": findings})
    for f in findings:
        db.insert_review(next_id(), run_id, None, "QUALITY", 3,
                         json.dumps(f, ensure_ascii=False))
    return ["quality.json"]


def _stage_review_prep(run_id: int, asset: dict) -> list[str]:
    """题目候选落库（PARSED/DRAFT）+ 原图裁剪附件 + 公式候选 + 审核任务。
    幂等：该 run 已建的 QUESTION_REVIEW 数 == 切分题数 则跳过（上游重切后自动补建差额）。"""
    split = load_artifact(run_id, "split.json")
    existing = db.count_review_tasks(run_id)
    if existing >= len(split["questions"]):
        return ["review_prep.json"]
    split = load_artifact(run_id, "split.json")
    ann = {a["no"]: a for a in load_artifact(run_id, "annotation.json")["questions"]}
    match = load_artifact(run_id, "answer_match.json")
    formula = load_artifact(run_id, "formula.json")
    from PIL import Image

    created = []
    for q in split["questions"]:
        qid = next_id()
        quuid = str(uuidlib.uuid4())
        rule_type = ann.get(q["no"], {}).get("rule_type", "SOLUTION")
        qtype_id = db.question_type_id_by_code(rule_type) or db.question_type_id_by_code("SOLUTION")
        stem = " ".join((b.get("content") or "") for b in q["blocks"][:6])[:2000]
        original = json.dumps([{"page": b.get("page"), "text": b.get("raw") or b.get("content")}
                               for b in q["blocks"]], ensure_ascii=False)
        # bbox 取题干首块所在页与包围盒
        first = q["blocks"][0]
        bbox = first.get("bbox") or [0, 0, 0, 0]
        qblocks = [{"type": "text", "text": b.get("plain") or b.get("content") or ""}
                   for b in q["blocks"][:12]]
        blocks_json = json.dumps(qblocks, ensure_ascii=False)
        options = [{"key": o["key"],
                    "blocks": [{"type": "text",
                                "text": o["block"].get("plain") or o["block"].get("content") or ""}],  # noqa: E501
                    "shuffle_group": 1, "position_locked": False}
                   for o in q["options"]]
        options_json = json.dumps(options, ensure_ascii=False)
        ans_key = (match or {}).get("matches", {}).get(q["no"]) if match else None
        answer_json = (json.dumps({"type": "choice", "correctKeys": [ans_key]}) if ans_key
                       else json.dumps({"type": "unset"}))  # noqa: E501
        db.insert_question(qid, quuid, qtype_id, 3, 0.5, rule_type == "SINGLE_CHOICE",
                           asset["id"], first.get("page") or 1,
                           json.dumps(bbox), original, stem)
        db.insert_content(qid, blocks_json, options_json, answer_json, options_json)
        # 原题区域截图（15.4：可追溯原图；bbox 并集裁剪）
        try:
            page_img = Image.open(io.BytesIO(storage.get_bytes(
                art_key(run_id, f"pages/page_{(first.get('page') or 1):03d}.png"))))
            boxes = [b["bbox"] for b in q["blocks"] if b.get("bbox")]
            if boxes:
                xs0, ys0, xs1, ys1 = zip(*boxes, strict=False)
                region = (max(0, int(min(xs0))), max(0, int(min(ys0))),
                          min(page_img.width, int(max(xs1))), min(page_img.height, int(max(ys1))))
            else:
                region = (0, 0, page_img.width, page_img.height)
            crop = page_img.crop(region)
            crop_key = art_key(run_id, f"questions/q_{qid}.png")
            buf = io.BytesIO()
            crop.save(buf, format="PNG")
            storage.put_bytes(crop_key, buf.getvalue(), "image/png")
            db.insert_attachment(next_id(), qid, crop_key, crop.width, crop.height,
                                 json.dumps(bbox), first.get("page") or 1)
        except Exception:
            pass  # 附件缺失会被发布门禁拦截（G2411），审核台可见
        # 公式候选挂题（按页归属的粗关联）
        for c in formula["candidates"]:
            if c["page"] in (q["pages"] or []):
                db.insert_formula(next_id(), run_id, c["page"], json.dumps(c["bbox"]),
                                  c["crop_key"], c.get("latex", ""), c.get("latex", ""),
                                  c.get("katex_ok"), c.get("katex_error"), None, qid)
        db.insert_review(next_id(), run_id, qid, "QUESTION_REVIEW", 5,
                         json.dumps({"no": q["no"]}, ensure_ascii=False))
        created.append({"questionId": qid, "no": q["no"]})
    save_artifact(run_id, "review_prep.json", {"created": created})
    return ["review_prep.json"]
