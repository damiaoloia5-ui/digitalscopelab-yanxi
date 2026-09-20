"""Extract text context around each detected formula region.

For every formula crop in data/gt/formula_manifest.json, pull the nearest
text-layer words (above/below the bbox) from the source PDF page. The context
anchors each region to its question text so GT transcription can be
cross-checked against the known exam content.
"""

from __future__ import annotations

import json
from pathlib import Path

import fitz

ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "data" / "gt" / "formula_manifest.json"
PDF_DIR = ROOT / "data"
OUT = ROOT / "data" / "gt" / "formula_context.json"

PDF_MAP = {
    "math2m1": "math_2022_m1.pdf",
    "math2m2": "math_2022_m2.pdf",
    "math3m1": "math_2023_m1.pdf",
    "math3m3": "math_2023_m3.pdf",
    "cs408t15": "cs408_2015.pdf",
    "cs408t17": "cs408_2017.pdf",
    "cs408s21": "cs408_2021.pdf",
}

# vertical band (pdf points) above/below the region to capture context lines
BAND = 26.0


def main() -> None:
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
    docs = {tag: fitz.open(PDF_DIR / pdf) for tag, pdf in PDF_MAP.items()}
    out: list[dict] = []
    for item in manifest:
        page_id = item["page_id"]  # e.g. math2m1_p1
        tag, pno = page_id.rsplit("_p", 1)
        page_no = int(pno)
        bbox = item["bbox_pdf"]  # x0, y0, x1, y1 in pdf points
        doc = docs[tag]
        if page_no - 1 >= len(doc):
            continue
        page = doc[page_no - 1]
        x0, y0, x1, y1 = bbox
        # words in the vertical band above the region, same page
        words = page.get_text("words")  # x0,y0,x1,y1,word,block,line,word_no
        above: list[str] = []
        below: list[str] = []
        for w in words:
            wx0, wy0, wy1, text = w[0], w[1], w[3], w[4]
            if wy1 <= y0 and wy1 >= y0 - BAND and wx0 < x1 + 120:
                above.append((wy1, wx0, text))
            elif wy0 >= y1 and wy0 <= y1 + BAND and wx0 < x1 + 120:
                below.append((wy0, wx0, text))
        above.sort(key=lambda t: (-t[0], t[1]))
        below.sort(key=lambda t: (t[0], t[1]))
        # inline words on the same line (inside vertical span of the region)
        inline = [
            (w[0], w[4])
            for w in words
            if w[1] < y1 and w[3] > y0 and not (w[2] <= x0 or w[0] >= x1)
        ]
        inline.sort()
        rec = {
            "id": item["formula_id"],
            "tag": tag,
            "page": page_no,
            "bbox_pdf": bbox,
            "text_above": " ".join(t for _, _, t in above)[-200:],
            "text_inline": " ".join(t for _, t in inline)[-160:],
            "text_below": " ".join(t for _, _, t in below)[:200],
        }
        out.append(rec)
    OUT.write_text(json.dumps(out, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"wrote {len(out)} context records -> {OUT}")


if __name__ == "__main__":
    main()
