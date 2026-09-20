"""Synthesize per-crop formula predictions from whole-page pipeline outputs.

The crop-level runner only exists for Paddle's FormulaRecognition. For a fair
"end-to-end pipeline" comparison we also derive per-crop predictions from each
engine's page-level blocks: pick blocks overlapping the GT crop bbox and join
their math content (PP: formula blocks + $...$ segments inside text blocks;
Surya: formula blocks split from <math> markup).
Writes results/<engine>/formula_crops_from_pages.json (evaluate.py compatible).
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

DOLLAR_RE = re.compile(r"\$([^$]+)\$")


def math_content(block: dict) -> str:
    if block["label"] == "formula":
        return block.get("content") or ""
    if block["label"] == "text":
        parts = DOLLAR_RE.findall(block.get("content") or "")
        return " ".join(parts)
    return ""


def overlap_frac(crop: list[float], box: list[float]) -> float:
    ox = max(0, min(crop[2], box[2]) - max(crop[0], box[0]))
    oy = max(0, min(crop[3], box[3]) - max(crop[1], box[1]))
    inter = ox * oy
    ca = (crop[2] - crop[0]) * (crop[3] - crop[1])
    return inter / ca if ca > 0 else 0.0


def main() -> None:
    engine = sys.argv[1]
    src = ROOT / "results" / engine / "pages_structure.json"
    man = json.loads((ROOT / "data/gt/formula_manifest.json").read_text(encoding="utf-8"))
    pages = json.loads(src.read_text(encoding="utf-8"))["pages"]
    scale = 200 / 72.0
    results = []
    for m in man:
        x0, y0, x1, y1 = [v * scale for v in m["bbox_pdf"]]
        page = next((p for p in pages if p["page_id"] == m["page_id"]), None)
        best = ""
        best_ov = 0.0
        if page:
            for b in page["blocks"]:
                if not b.get("bbox"):
                    continue
                ov = overlap_frac([x0, y0, x1, y1], b["bbox"])
                if ov > best_ov:
                    best_ov = ov
                    best = math_content(b)
        results.append({"formula_id": m["formula_id"], "latex": best, "overlap": round(best_ov, 3)})
    out_dir = ROOT / "results" / f"{engine}_page"
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / "pages_structure.json").write_text(src.read_text(encoding="utf-8"), encoding="utf-8")
    out = out_dir / "formula_crops.json"
    out.write_text(
        json.dumps({"meta": {"engine": f"{engine} (page-block derived)"}, "results": results}, ensure_ascii=False),
        encoding="utf-8",
    )
    cov = sum(1 for r in results if r["latex"])
    print(f"{engine}_page: {cov}/{len(results)} crops have overlapping math content -> {out}")


if __name__ == "__main__":
    main()
