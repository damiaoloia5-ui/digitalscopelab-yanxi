"""PDF → 题目包提取（自动采集核心；公式保真红线）。

两种模式自动判定：
- text  （文字版 PDF，嵌入文本直取）：普通行走文本块；**公式行（数学符号密度
  判定）切原图**入 image 块——宁可不漂亮，不能错（D2 实测 OCR 公式 65% 不达标
  的保守对策）。选项行含公式 → 整选项切图。
- scanned（扫描版，无嵌入文本）：整页截图，返回页图包提示人工切题（100% 保真，
  不做不可靠的自动 OCR 公式转换）。

输出与后台「批量导入」JSON 字段一一对应（questionTypeCode 由前端按环境映射为
questionTypeId）；全部 DRAFT 入库走人审（Content Gate 不绕过）。
"""

from __future__ import annotations

import re
import uuid

import fitz  # PyMuPDF

from app.storage import put_bytes

# 数学符号集（公式行判定；CJK 之外的可信信号）
_MATH_CHARS = set("∑∫√π∞±×÷≤≥≠≈∈∪∩∂∇′″°⊥∥∠≡∝→←↔⇒∴∵⊕⊗∀∃")
_MATH_HINT = re.compile(r"[\\^_]\s*[{(\[]|\bfrac\b|\blim\b|\bsin\b|\bcos\b|\btan\b|\bln\b|\blog\b")

_Q_DOT = re.compile(r"^(\d{1,2})[．.](?!\d)")
_Q_PAREN = re.compile(r"^[（(](\d{1,2})[）)]")
_SECTION_HEAD = re.compile(r"^[一二三四五六七八九十]+、")
_OPTION = re.compile(r"^[（(]?\s*([A-D])\s*[）)．.、]")
_ANSWER_HEAD = re.compile(r"^(参考答案|答案|试题答案|标准答案)")
# 答案对："1.C" / "12.AB"（多选）/ "3、D" —— 一行多对（"1.C 2.A 3.B"）逐对解析
_ANSWER_PAIR = re.compile(r"([1-9]\d?)\s*[.、．:：]?\s*([A-D]{1,4})(?![A-Za-z])")
# 答案区文本对（填空/解答参考）："5. y=3x-2  6. 12" → {5: "y=3x-2"}（选项对已被 _ANSWER_PAIR 消化）
_ANSWER_TEXT_PAIR = re.compile(
    r"([1-9]\d?)\s*[.、．:：]\s*(?![A-D][^A-Za-z0-9])(\S.{0,79}?)(?=\s+[1-9]\d?\s*[.、．:：]\s|$)"
)
# 行内多选项标记："（A）0 （B）1 （C）2 （D）3" 整行成一个选项 A 的场景按标记切分
_OPTION_INLINE = re.compile(r"[（(]\s*([A-D])\s*[）)．.、]")

# 章节词 → 题型 code（前端映射为环境 questionTypeId）
_SECTION_TYPE: list[tuple[str, str]] = [
    ("选择", "SINGLE_CHOICE"),
    ("填空", "FILL_BLANK"),
    ("解答", "SOLUTION"),
    ("综合", "COMPREHENSIVE"),
    ("应用", "COMPREHENSIVE"),
]

_UPLOAD_WARNINGS: list[str] = []


def _is_formula_line(text: str) -> bool:
    """数学符号密度判定：密度 ≥10% 或符号数 ≥3 或带 LaTeX 形态 → 公式行。"""
    s = text.strip()
    if not s:
        return False
    math_count = sum(1 for ch in s if ch in _MATH_CHARS)
    if len(s) <= 6 and math_count >= 2:
        return True
    if math_count >= 3:
        return True
    if math_count / max(len(s), 1) >= 0.10:
        return True
    return bool(_MATH_HINT.search(s))


def _section_type_code(text: str) -> str | None:
    for word, code in _SECTION_TYPE:
        if word in text:
            return code
    return None


def _pad(bbox, rect, pad: float = 2.5):
    x0, y0, x1, y1 = bbox
    return fitz.Rect(
        max(x0 - pad, 0), max(y0 - pad, 0), min(x1 + pad, rect.width), min(y1 + pad, rect.height)
    )


def _crop_png(page: fitz.Page, bbox, dpi: int) -> bytes:
    pix = page.get_pixmap(dpi=dpi, clip=_pad(bbox, page.rect))
    return pix.tobytes("png")


def _upload(key: str, data: bytes, content_type: str, upload: bool) -> str:
    """上传图片；失败/未开 → 占位 key（导入预览降级，不中断提取）。"""
    if not upload:
        return key
    try:
        put_bytes(key, data, content_type)
        return key
    except Exception as e:  # noqa: BLE001（对象存储不可用不阻断提取）
        _UPLOAD_WARNINGS.append(f"{key}: {e}")
        return key


def _parse_answers(lines: list[dict]) -> tuple[dict[int, list[str]], dict[int, str]]:
    """答案区解析：'参考答案' 标题后 →
    - 选择键对 '1.C 2.A …'（一行多对）→ {题号: [keys]}
    - 文本对（填空/解答参考）'5. y=3x-2  6. 12' → {题号: 文本}（选项对先行消化）
    """
    answers: dict[int, list[str]] = {}
    texts: dict[int, str] = {}
    in_answer_zone = False
    hit_run = 0
    for ln in lines:
        t = ln["text"].strip()
        if _ANSWER_HEAD.match(t):
            in_answer_zone = True
            continue
        if not in_answer_zone:
            continue
        pairs = _ANSWER_PAIR.findall(t)
        if pairs:
            for no_str, keys in pairs:
                answers[int(no_str)] = list(keys)
            hit_run += len(pairs)
            continue
        for no_str, text in _ANSWER_TEXT_PAIR.findall(t):
            texts[int(no_str)] = text.strip()
            hit_run += 1
        if hit_run >= 3 and t and not re.match(r"^[1-9]", t):
            break
    return answers, texts


def extract_pdf(pdf_bytes: bytes, upload: bool = True, dpi: int = 200) -> dict:
    """主入口：PDF 字节 → {mode, pages, questions, stats, warnings}。"""
    _UPLOAD_WARNINGS.clear()
    run_id = uuid.uuid4().hex[:12]
    doc = fitz.open(stream=pdf_bytes, filetype="pdf")

    # 行序抽取（带页码与 bbox）
    lines: list[dict] = []
    total_chars = 0
    for pi in range(doc.page_count):
        page = doc[pi]
        td = page.get_text("dict")
        for block in td.get("blocks", []):
            if block.get("type") != 0:
                continue
            for line in block.get("lines", []):
                text = "".join(span["text"] for span in line.get("spans", [])).strip()
                if text:
                    total_chars += len(text)
                    lines.append({"page": pi, "bbox": line["bbox"], "text": text})

    avg_chars = total_chars / max(doc.page_count, 1)

    # ---- 扫描版：整页截图 + 人工切题提示 ----
    if avg_chars < 60:
        page_images = []
        for pi in range(min(doc.page_count, 60)):
            key = f"content/acq/{run_id}/page-{pi + 1}.png"
            data = _crop_png(doc[pi], doc[pi].rect, dpi)
            _upload(key, data, "image/png", upload)
            page_images.append({"page": pi + 1, "storageKey": key})
        return {
            "mode": "scanned",
            "pages": doc.page_count,
            "pageImages": page_images,
            "questions": [],
            "stats": {
                "questions": 0,
                "formulaImages": 0,
                "needsManual": True,
                "note": "扫描版 PDF：已按页切图（100% 保真）。"
                        "请在审核台人工按页切题，或改用文字版 PDF。",
            },
            "warnings": list(_UPLOAD_WARNINGS),
        }

    # ---- 文字版：切题 + 公式行切图 ----
    answers, answer_texts = _parse_answers(lines)
    questions: list[dict] = []
    current: dict | None = None
    current_type: str | None = None
    formula_images = 0
    in_answer_zone = False

    def close_current() -> None:
        nonlocal current
        if current is None:
            return
        if current["rawLines"]:
            questions.append(
                _finalize(current, answers.get(current["no"]), answer_texts.get(current["no"]))
            )
        current = None

    def new_question(no: int) -> None:
        nonlocal current
        close_current()
        current = {
            "no": no,
            "typeCode": current_type,
            "lines": [],
            "rawLines": [],
            "options": [],
        }

    for ln in lines:
        t = ln["text"].strip()
        sec_m = _SECTION_HEAD.match(t)
        if sec_m:
            code = _section_type_code(t)
            if code:
                current_type = code
            close_current()
            continue
        if _ANSWER_HEAD.match(t):
            in_answer_zone = True
            close_current()
            continue
        if in_answer_zone:
            continue
        opt_m = _OPTION.match(t)
        if opt_m and current is not None:
            # 同行多选项（"（A）0 （B）1 （C）2 （D）3"）：按标记切分
            # ——整行当一个选项会让答案配不上键
            marks = list(_OPTION_INLINE.finditer(t))
            if len(marks) >= 2:
                for i, m in enumerate(marks):
                    end = marks[i + 1].start() if i + 1 < len(marks) else len(t)
                    seg = t[m.start():end].strip()
                    current["options"].append({"key": m.group(1), "line": {**ln, "text": seg}})
            else:
                current["options"].append({"key": opt_m.group(1), "line": ln})
            continue
        q_m = _Q_DOT.match(t) or _Q_PAREN.match(t)
        if q_m and current_type is not None:
            no = int(q_m.group(1))
            # 题号约束：从 1 起、严格递增——滤掉公式残留 "(0)"、解答题内子题
            # "(1)(2)"（并入题干）等真实 PDF 行切分噪声（实测 2023 数一）
            if (current is None and no >= 1) or (current is not None and no > current["no"]):
                new_question(no)
        if current is not None:
            current["lines"].append(ln)
            current["rawLines"].append(t)
    close_current()

    # 组装输出
    out_questions: list[dict] = []
    for q in questions:
        stem_blocks: list[dict] = []
        pending: list[str] = []
        conf_lines = formula_lines = 0
        for ln in q["lines"]:
            if _is_formula_line(ln["text"]):
                formula_lines += 1
                if pending:
                    stem_blocks.append({"type": "text", "text": _join(pending)})
                    pending = []
                key = f"content/acq/{run_id}/q{q['no']}-f{formula_lines}.png"
                data = _crop_png(doc[ln["page"]], ln["bbox"], dpi)
                _upload(key, data, "image/png", upload)
                formula_images += 1
                stem_blocks.append({"type": "image", "storageKey": key, "alt": "公式（原图保真）"})
            else:
                conf_lines += 1
                pending.append(ln["text"])
        if pending:
            stem_blocks.append({"type": "text", "text": _join(pending)})

        options_out = []
        for o in q["options"]:
            if _is_formula_line(o["line"]["text"]):
                key = f"content/acq/{run_id}/q{q['no']}-opt{o['key']}.png"
                data = _crop_png(doc[o["line"]["page"]], o["line"]["bbox"], dpi)
                _upload(key, data, "image/png", upload)
                formula_images += 1
                options_out.append(
                    {
                        "key": o["key"],
                        "blocks": [{"type": "image", "storageKey": key,
                                    "alt": f"选项{o['key']}（原图保真）"}],
                    }
                )
            else:
                options_out.append(
                    {"key": o["key"], "blocks": [{"type": "text", "text": o["line"]["text"]}]}
                )

        answer: dict = {}
        if q["typeCode"] in ("SINGLE_CHOICE", "MULTI_CHOICE", "TRUE_FALSE") and q.get("answerKeys"):
            valid = [k for k in q["answerKeys"] if k in {o["key"] for o in options_out}]
            if valid:
                answer = {"correctKeys": valid}
        elif q["typeCode"] == "FILL_BLANK" and q.get("answerText"):
            # 填空参考答案（多空按空白切分，一一对应；门禁 G2404 认 blanks[].standard）
            sep = " .;，；、"
            parts = [
                p.strip(sep) for p in str(q["answerText"]).split() if p.strip(sep)
            ]
            fallback = [{"standard": str(q["answerText"])}]
            answer = {"blanks": [{"standard": p} for p in parts] or fallback}
        elif q["typeCode"] in ("SOLUTION", "COMPREHENSIVE") and q.get("answerText"):
            answer = {"reference": str(q["answerText"])}

        total_lines = conf_lines + formula_lines
        out_questions.append(
            {
                "no": q["no"],
                "questionTypeCode": q["typeCode"],
                "stemBlocks": stem_blocks,
                "stemText": _join(q["rawLines"])[:2000],
                "options": options_out,
                "answer": answer,
                "answerFound": bool(answer),
                "confidence": round(conf_lines / total_lines, 2) if total_lines else 0.0,
            }
        )

    needs_manual = len(out_questions) < 3
    return {
        "mode": "text",
        "pages": doc.page_count,
        "questions": out_questions,
        "stats": {
            "questions": len(out_questions),
            "formulaImages": formula_images,
            "needsManual": needs_manual,
            "note": (
                "提取题数偏少，请人工核对切题边界"
                if needs_manual
                else "文字版提取完成；公式行已按原图保真，答案已尽力抽取（缺失项在审核台补）"
            ),
        },
        "warnings": list(_UPLOAD_WARNINGS),
    }


def _join(parts: list[str]) -> str:
    return re.sub(r"\s+", " ", "".join(p + " " for p in parts)).strip()


def _finalize(q: dict, answer_keys: list[str] | None, answer_text: str | None = None) -> dict:
    q["answerKeys"] = answer_keys or []
    q["answerText"] = answer_text
    return q
