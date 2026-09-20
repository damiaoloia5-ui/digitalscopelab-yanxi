"""Build text GT (from PDF text layers) and layout GT (question starts).

Text GT  : every digital page's text layer stored verbatim + a normalized
           variant used by CER scoring. Scanned pages get a placeholder to be
           filled by VLM-assisted manual transcription.
Layout GT: question-number start positions per page (regex on the text layer)
           plus figure/table hints (embedded images & vector drawing density).
"""

from __future__ import annotations

import json
import re
from pathlib import Path

import fitz

ROOT = Path(__file__).resolve().parents[1]
PDF_MAP = {
    "math2m1": "math_2022_m1.pdf",
    "math2m2": "math_2022_m2.pdf",
    "math3m1": "math_2023_m1.pdf",
    "math3m3": "math_2023_m3.pdf",
    "cs408t15": "cs408_2015.pdf",
    "cs408t17": "cs408_2017.pdf",
    "cs408s21": "cs408_2021.pdf",
}
TEXT_DIR = ROOT / "data" / "gt" / "text"
LAYOUT_DIR = ROOT / "data" / "gt" / "layout"
TEXT_DIR.mkdir(parents=True, exist_ok=True)
LAYOUT_DIR.mkdir(parents=True, exist_ok=True)

# 题号模式：中文括号数字（数学卷）与 "1．"/"12." （408 卷），及大题节标题
Q_PATTERNS = [
    re.compile(r"^[（(](\d{1,2})[）)]"),  # （1） (12)
    re.compile(r"^(\d{1,2})[．.](?!\d)"),  # 1． 12.
]
SECTION_PATTERNS = [
    re.compile(r"^[一二三]、"),
]


def normalize_for_cer(text: str) -> str:
    """CER 比对用的规范化：去空白、全角转半角（字母数字）、统一常见标点。"""
    t = text.replace("\n", "").replace(" ", "").replace("\u3000", "")
    t = t.replace("（", "(").replace("）", ")")
    t = t.replace("，", ",").replace("；", ";").replace("：", ":")
    return t


def main() -> None:
    pages = json.loads((ROOT / "data" / "gt" / "pages_manifest.json").read_text(encoding="utf-8"))
    docs = {tag: fitz.open(ROOT / "data" / pdf) for tag, pdf in PDF_MAP.items()}
    layout: dict[str, dict] = {}
    for p in pages:
        pid = p["page_id"]
        tag, pno = pid.rsplit("_p", 1)
        doc = docs[tag]
        page = doc[int(pno) - 1]
        raw = p.get("pdf_text") or ""
        (TEXT_DIR / f"{pid}.txt").write_text(raw, encoding="utf-8")
        (TEXT_DIR / f"{pid}.norm.txt").write_text(normalize_for_cer(raw), encoding="utf-8")
        rec: dict = {"page_id": pid, "kind": p["kind"], "has_text_layer": bool(raw.strip())}
        if raw.strip():
            qs: list[dict] = []
            for ln, line in enumerate(raw.splitlines()):
                s = line.strip()
                if not s:
                    continue
                for pat in Q_PATTERNS:
                    m = pat.match(s)
                    if m:
                        qs.append({"line": ln, "q": int(m.group(1)), "preview": s[:24]})
                        break
                else:
                    if any(sp.match(s) for sp in SECTION_PATTERNS):
                        qs.append({"line": ln, "q": "section", "preview": s[:24]})
            rec["question_starts"] = qs
        rec["images"] = len(page.get_images(full=True))
        dr = page.get_drawings()
        rec["drawings"] = len(dr)
        layout[pid] = rec
    (LAYOUT_DIR / "layout_gt.json").write_text(
        json.dumps(layout, ensure_ascii=False, indent=1), encoding="utf-8"
    )
    print(f"text GT: {len(pages)} pages -> {TEXT_DIR}")
    print(f"layout GT -> {LAYOUT_DIR / 'layout_gt.json'}")
    for pid, rec in layout.items():
        if rec.get("question_starts"):
            qs = [str(q["q"]) for q in rec["question_starts"]]
            print(f"  {pid}: questions={','.join(qs)} imgs={rec['images']} drawings={rec['drawings']}")


if __name__ == "__main__":
    main()
