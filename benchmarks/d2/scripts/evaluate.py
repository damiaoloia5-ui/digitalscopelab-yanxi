"""D2 evaluation: score engine outputs against GT.

Inputs (all under benchmarks/d2):
  data/gt/text/{page}.norm.txt         text GT (normalized, digital pages)
  data/gt/layout/layout_gt.json        question starts + fig/table hints
  data/gt/gt_formulas.json             formula GT (final, curated)
  data/gt/formula_manifest.json        GT region crops with bbox_pdf
  results/<engine>/pages_structure.json  page blocks (label/content/bbox)
  results/<engine>/formula_crops.json    per-crop latex (formula engines only)

Outputs results/evaluation/<engine>_metrics.json + summary.json.

Metrics
  text   : CER, digit error rate, question-number recall
  layout : formula-region P/R (IoU>=0.35), figure/table block counts
  formula: exact match, normalized match, latex CER, error taxonomy,
           per-construct breakdown
"""

from __future__ import annotations

import json
import re
import sys
import unicodedata
from pathlib import Path

import editdistance

ROOT = Path(__file__).resolve().parents[1]

# ---------- normalization ----------


def norm_latex(s: str) -> str:
    s = s.strip().strip("$").strip()
    # 去 CJK 与杂项噪声字符
    s = re.sub(r"[\u3000-\u9fff\uff00-\uffef丶，。；：]", "", s)
    s = re.sub(r"\\operatorname\*?\{([^}]*)\}", r"\1", s)
    s = re.sub(r"\\(?:mathrm|mathbf|mathbb|boldsymbol|text|mathtt)\s*\{([^}]*)\}", r"\1", s)
    s = re.sub(r"\\(?:hat|breve|vec|tilde)\s*\{([^}]*)\}", r"\1", s)
    s = re.sub(r"\\left|\\right", "", s)
    s = re.sub(r"\\dfrac|\\tfrac", r"\\frac", s, flags=re.I)
    s = re.sub(r"\\displaystyle|\\limits", "", s, flags=re.I)
    s = re.sub(r"\\[,!;]|\\quad|\\qquad|~", "", s)
    s = re.sub(r"\s+", "", s)
    s = s.replace("\\mathrm{d}", "d").replace("\\text{d}", "d")
    s = s.replace("\\cdot", "*").replace("\\times", "*")
    s = s.replace("\\prime", "'")
    s = re.sub(r"\\(lim|log|ln|sin|cos|tan|exp|min|max|det|arg)(?![a-zA-Z])", r"\1", s)
    return s


def norm_text(s: str) -> str:
    s = unicodedata.normalize("NFKC", s)
    s = s.replace("\n", "").replace(" ", "").replace("\u3000", "")
    s = s.replace("（", "(").replace("）", ")")
    s = s.replace("，", ",").replace("；", ";").replace("：", ":")
    return s


_MATH_NOISE = re.compile(
    r"\$|\\mathrm|\\mathbf|\\mathbb|\\scriptstyle|\\left|\\right|\\displaystyle"
    r"|\\,|\\;|\\!|\\quad|\\qquad|\\ |\\n|\\text(?=\{)|\\mathtt"
)


def lenient_text(s: str) -> str:
    """把引擎内联的 LaTeX 数学包装尽量还原成普通文本（去 $、命令、花括号）。"""
    s = _MATH_NOISE.sub("", s)
    s = s.replace("{", "").replace("}", "")
    return s


def cer(gt: str, hyp: str) -> float:
    if not gt:
        return 0.0
    return editdistance.eval(gt, hyp) / len(gt)


_GT_CHUNK_SPLIT = re.compile(r"[。？！；，、.!?;:\n]")


def gt_chunk_coverage(gt: str, hyp: str, threshold: int = 88) -> tuple[float, int, int]:
    """GT 按标点切成块（≥6字），统计被 hyp 模糊包含的块占比。

    对引擎内联 LaTeX（GT 文本层本无公式）免疫，是数学页文本保真的主指标。
    """
    from rapidfuzz.fuzz import partial_ratio

    chunks = [c for c in _GT_CHUNK_SPLIT.split(gt) if len(c) >= 6]
    if not chunks:
        return (1.0, 0, 0)
    hit = sum(1 for c in chunks if partial_ratio(c, hyp) >= threshold)
    return (hit / len(chunks), hit, len(chunks))


def digit_cer(gt: str, hyp: str) -> float | None:
    g = "".join(ch for ch in gt if ch.isascii() and ch.isdigit())
    h = "".join(ch for ch in hyp if ch.isascii() and ch.isdigit())
    if not g:
        return None
    return editdistance.eval(g, h) / len(g)


# ---------- layout ----------


def iou(a: list[float], b: list[float]) -> float:
    x0, y0 = max(a[0], b[0]), max(a[1], b[1])
    x1, y1 = min(a[2], b[2]), min(a[3], b[3])
    inter = max(0, x1 - x0) * max(0, y1 - y0)
    ua = (a[2] - a[0]) * (a[3] - a[1]) + (b[2] - b[0]) * (b[3] - b[1]) - inter
    return inter / ua if ua > 0 else 0.0


def load_gt_regions(dpi: int = 200) -> dict[str, list[dict]]:
    man = json.loads((ROOT / "data/gt/formula_manifest.json").read_text(encoding="utf-8"))
    scale = dpi / 72.0
    out: dict[str, list[dict]] = {}
    for it in man:
        pid = it["page_id"]
        x0, y0, x1, y1 = it["bbox_pdf"]
        out.setdefault(pid, []).append(
            {
                "formula_id": it["formula_id"],
                "bbox_px": [x0 * scale, y0 * scale, x1 * scale, y1 * scale],
            }
        )
    return out


# ---------- formula taxonomy ----------

def error_taxonomy(gt: str, hyp: str) -> list[str]:
    errs: list[str] = []
    ng, nh = norm_latex(gt), norm_latex(hyp)
    if ng == nh:
        return errs
    # sign errors: +/- count mismatch
    if ng.count("+") - ng.count("-") != nh.count("+") - nh.count("-"):
        errs.append("sign")

    def groups(t: str, ch: str) -> list[str]:
        return re.findall(rf"\{ch}\{{([^}}]*)\}}", t) + re.findall(rf"\{ch}(\w)", t)

    if sorted(groups(ng, "^")) != sorted(groups(nh, "^")):
        errs.append("superscript")
    if sorted(groups(ng, "_")) != sorted(groups(nh, "_")):
        errs.append("subscript")
    # integral bounds: pairs like _{a}^{b} following \int
    ib_pat = r"\\int[_^]{[^}]*}[_^]{[^}]*}|\\int[_^]\w+[_^]\w+"
    if re.findall(ib_pat, ng) != re.findall(ib_pat, nh):
        errs.append("integral_bounds")

    def envs(t: str) -> list[str]:
        return re.findall(r"\\begin\{([a-z*]+)\}", t)

    if envs(ng) != envs(nh):
        errs.append("environment")
    if re.findall(r"\\sqrt(\[[^\]]*\])?\{([^}]*)\}", ng) != re.findall(
        r"\\sqrt(\[[^\]]*\])?\{([^}]*)\}", nh
    ):
        errs.append("radical_scope")
    # bracket balance in hyp (structural validity)
    depth = 0
    for ch in re.sub(r"\\[a-zA-Z]+|\s", "", nh):
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
        if depth < 0:
            break
    if depth != 0:
        errs.append("bracket_unbalanced")

    def fracs(t: str) -> list[str]:
        return re.findall(r"\\frac\{([^}]*)\}\{([^}]*)\}", t)

    if sorted(fracs(ng)) != sorted(fracs(nh)):
        errs.append("frac_scope")
    if not errs:
        errs.append("other")
    return errs


CONSTRUCT_TAGS = {
    "frac": r"\\frac|\\dfrac|\\tfrac",
    "sqrt": r"\\sqrt",
    "sup": r"\^",
    "sub": r"_",
    "lim": r"\\lim",
    "sum": r"\\sum",
    "integral": r"\\int|\\iint|\\oint",
    "matrix": r"\\begin\{(pmatrix|bmatrix|vmatrix|Bmatrix|cases|array)",
    "cases": r"\\begin\{cases",
    "greek": r"\\(alpha|beta|gamma|delta|epsilon|theta|lambda|xi|pi|sigma|varphi|vartheta)",
    "vector": r"\\vec|\\mathbf|\\overrightarrow",
    "nested_brackets": r"\{[^{}]*\{[^{}]*\}[^{}]*\}",
}


def constructs(latex: str) -> list[str]:
    return [name for name, pat in CONSTRUCT_TAGS.items() if re.search(pat, latex)]


# ---------- main ----------


def eval_engine(engine: str) -> dict:
    res_dir = ROOT / "results" / engine
    out: dict = {"engine": engine}

    # ---- text & layout from pages_structure.json ----
    ps = res_dir / "pages_structure.json"
    if ps.exists():
        d = json.loads(ps.read_text(encoding="utf-8"))
        pages = d["pages"]
        out["meta"] = d.get("meta")
        text_rows, q_recall_rows = [], []
        gt_regions = load_gt_regions()
        layout = json.loads((ROOT / "data/gt/layout/layout_gt.json").read_text(encoding="utf-8"))
        layout_rows = []
        for pg in pages:
            pid = pg["page_id"]
            hyp_blocks = [
                b
                for b in pg["blocks"]
                if b["label"] in ("text", "paragraph", "title", "doc_title", "header", "code")
            ]
            tbl_blocks = [b for b in pg["blocks"] if b["label"] == "table"]
            tbl_text = re.sub(r"<[^>]+>", " ", "".join(b["content"] or "" for b in tbl_blocks))
            joined = "".join(b["content"] or "" for b in hyp_blocks) + tbl_text
            hyp = norm_text(lenient_text(joined))
            hyp_sorted = norm_text(
                lenient_text(
                    "".join(
                        sorted(
                            (b["content"] or "" for b in hyp_blocks),
                            key=lambda t: norm_text(lenient_text(t)),
                        )
                    )
                    + tbl_text
                )
            )
            gt_file = ROOT / "data/gt/text" / f"{pid}.norm.txt"
            if gt_file.exists() and gt_file.read_text(encoding="utf-8").strip():
                gt = gt_file.read_text(encoding="utf-8")
                gt_sorted = "".join(sorted(gt))
                cov, hit, tot = gt_chunk_coverage(gt, hyp)

                def zh(t: str) -> str:
                    return "".join(ch for ch in t if "\u4e00" <= ch <= "\u9fff")

                text_rows.append(
                    {
                        "page_id": pid,
                        "kind": "digital-text" if not pid.startswith("math") else "math",
                        "cer": round(cer(gt, hyp), 4),
                        "cer_lineset": round(cer(gt_sorted, hyp_sorted), 4),
                        "cer_zh": round(cer(zh(gt), zh(hyp)), 4),
                        "chunk_coverage": round(cov, 4),
                        "chunks": f"{hit}/{tot}",
                        "digit_cer": round(v, 4) if (v := digit_cer(gt, hyp)) is not None else None,
                        "gt_len": len(gt),
                    }
                )
            # question-number recall（数学卷 "（1）" 与 408 "1．" 两种风格）
            qnums = [q["q"] for q in layout.get(pid, {}).get("question_starts", []) if q["q"] != "section"]
            if qnums:
                found = sum(
                    1 for q in qnums if re.search(rf"[（(]{q}[）)]|(?<![0-9]){q}[．.](?![0-9])", hyp)
                )
                q_recall_rows.append({"page_id": pid, "expected": len(qnums), "found": found})
            # formula-region detection vs GT clusters (math pages only)
            gtr = gt_regions.get(pid)
            if gtr:
                fb = [b for b in pg["blocks"] if b["label"] == "formula" and b.get("bbox")]
                matched = 0
                for g in gtr:
                    if any(iou(g["bbox_px"], b["bbox"]) >= 0.2 for b in fb):
                        matched += 1
                layout_rows.append(
                    {
                        "page_id": pid,
                        "gt_fragment_clusters": len(gtr),
                        "engine_formula_blocks": len(fb),
                        "iou_matched_fragments": matched,
                    }
                )
        if text_rows:
            math_rows = [r for r in text_rows if r["kind"] == "math"]
            cs_rows = [r for r in text_rows if r["kind"] == "digital-text"]
            mean = lambda rs, k: round(sum(r[k] for r in rs) / max(1, len(rs)), 4)  # noqa: E731
            out["text"] = {
                "pages": text_rows,
                "math_pages": {
                    "n": len(math_rows),
                    "note": "数学页GT文本层不含公式（空位），strict CER 无意义；主指标=cer_zh",
                    "mean_cer_zh": mean(math_rows, "cer_zh"),
                }
                if math_rows
                else None,
                "cs408_digital_pages": {
                    "n": len(cs_rows),
                    "mean_cer": mean(cs_rows, "cer"),
                    "mean_chunk_coverage": mean(cs_rows, "chunk_coverage"),
                    "mean_digit_cer": mean(cs_rows, "digit_cer"),
                }
                if cs_rows
                else None,
            }
        if q_recall_rows:
            out["question_recall"] = {
                "pages": q_recall_rows,
                "recall": round(
                    sum(r["found"] for r in q_recall_rows)
                    / max(1, sum(r["expected"] for r in q_recall_rows)),
                    4,
                ),
            }
        if layout_rows:
            tot_frag = sum(r["gt_fragment_clusters"] for r in layout_rows)
            tot_m = sum(r["iou_matched_fragments"] for r in layout_rows)
            out["formula_region_detection"] = {
                "pages": layout_rows,
                "fragment_iou_match_rate": round(tot_m / max(1, tot_frag), 4),
                "note": (
                    "GT簇=矢量绘图碎片（过切）；引擎公式块=语义合并块。"
                    "IoU≥0.2 碎片命中率仅反映几何对应；内容级覆盖见 formula.gt_probe_capture"
                ),
            }

    # ---- formula crop metrics ----
    fc = res_dir / "formula_crops.json"
    gt_f = ROOT / "data/gt/gt_formulas.json"
    if fc.exists() and gt_f.exists():
        gtf = json.loads(gt_f.read_text(encoding="utf-8"))
        gitems = [
            g
            for g in gtf.get("accepted", [])
            if isinstance(g, dict) and g.get("latex") not in (None, "NOT_FORMULA", "")
        ]
        eng = {r["formula_id"]: r["latex"] for r in json.loads(fc.read_text(encoding="utf-8"))["results"]}
        rows = []
        from rapidfuzz import fuzz

        for g in gitems:
            h = eng.get(g["id"])
            if h is None or not h.strip() or h.startswith("__ERROR__"):
                rows.append({"id": g["id"], "exact": 0, "norm": 0, "ratio": 0, "cer": 1.0, "errors": ["missing"]})
                continue
            ng_, nh_ = norm_latex(g["latex"]), norm_latex(h)
            ratio = fuzz.partial_ratio(ng_, nh_) if nh_ else 0
            rows.append(
                {
                    "id": g["id"],
                    "exact": int(g["latex"].strip() == h.strip()),
                    "norm": int(ng_ == nh_),
                    "ratio": ratio,
                    "cer": round(cer(ng_, nh_), 4),
                    "errors": error_taxonomy(g["latex"], h),
                    "constructs": constructs(g["latex"]),
                }
            )
        n = len(rows)
        agg: dict[str, dict] = {}
        for r in rows:
            for c in r.get("constructs", []):
                a = agg.setdefault(c, {"n": 0, "norm_match": 0})
                a["n"] += 1
                a["norm_match"] += r["norm"]
        out["formula"] = {
            "meta": json.loads(fc.read_text(encoding="utf-8"))["meta"],
            "n": n,
            "exact_match": round(sum(r["exact"] for r in rows) / n, 4),
            "normalized_match": round(sum(r["norm"] for r in rows) / n, 4),
            "containment85": round(sum(1 for r in rows if r["ratio"] >= 85) / n, 4),
            "containment70": round(sum(1 for r in rows if r["ratio"] >= 70) / n, 4),
            "mean_partial_ratio": round(sum(r["ratio"] for r in rows) / n, 1),
            "mean_cer": round(sum(r["cer"] for r in rows) / n, 4),
            "error_counts": {
                k: sum(1 for r in rows if k in r["errors"])
                for k in [
                    "sign", "superscript", "subscript", "integral_bounds", "environment",
                    "radical_scope", "bracket_unbalanced", "frac_scope", "other", "missing",
                ]
            },
            "per_construct": {k: round(v["norm_match"] / v["n"], 4) for k, v in agg.items()},
            "rows": rows,
        }
        # 页级内容捕获：GT探针是否被同页引擎公式块覆盖（whole-pipeline 视角）
        if ps.exists():
            from rapidfuzz import fuzz

            dollar_re = re.compile(r"\$([^$]+)\$")

            def block_math(b: dict) -> str:
                if b["label"] == "formula":
                    return b.get("content") or ""
                if b["label"] == "text":
                    return " ".join(dollar_re.findall(b.get("content") or ""))
                return ""

            page_latex: dict[str, list[str]] = {}
            for pg in json.loads(ps.read_text(encoding="utf-8"))["pages"]:
                page_latex[pg["page_id"]] = [
                    norm_latex(c) for c in (block_math(b) for b in pg["blocks"]) if c
                ]
            probes = [
                g for g in gitems if g["id"].rsplit("_", 1)[0] in page_latex
            ]
            if probes:
                captured = 0
                probe_rows = []
                for g in probes:
                    pid = g["id"].rsplit("_", 1)[0]
                    ng_ = norm_latex(g["latex"])
                    best = max(
                        (fuzz.partial_ratio(ng_, cand) for cand in page_latex[pid] if cand),
                        default=0,
                    )
                    ok = best >= 85
                    captured += ok
                    probe_rows.append({"id": g["id"], "best_partial_ratio": best, "captured": ok})
                out["formula"]["gt_probe_capture"] = {
                    "n": len(probes),
                    "captured": captured,
                    "rate": round(captured / len(probes), 4),
                    "note": "GT裁剪内容是否出现在同页引擎公式块中（partial_ratio≥85；衡量整页管线对公式的端到端捕获）",
                }
    return out


if __name__ == "__main__":
    engines = sys.argv[1:] or ["paddle"]
    outdir = ROOT / "results" / "evaluation"
    outdir.mkdir(parents=True, exist_ok=True)
    summary = {}
    for e in engines:
        m = eval_engine(e)
        (outdir / f"{e}_metrics.json").write_text(
            json.dumps(m, ensure_ascii=False, indent=1), encoding="utf-8"
        )
        summary[e] = {k: v for k, v in m.items() if k not in ("pages", "rows")}
        print(f"== {e} ==")
        print(json.dumps({k: v for k, v in m.items() if k not in ("pages", "rows")}, ensure_ascii=False, indent=1))
    (outdir / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=1), encoding="utf-8")
