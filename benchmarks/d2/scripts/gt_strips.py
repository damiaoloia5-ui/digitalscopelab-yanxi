"""Stack formula crops vertically at full resolution into numbered strips.

The contact-sheet approach downscaled cells so much that VLM transcription
hallucinated. Strips keep every crop at native resolution; each crop gets a
red index tag so the VLM can reference it.
"""

from __future__ import annotations

import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
FORMULA_DIR = ROOT / "data" / "formulas"
OUT_DIR = ROOT / "data" / "gt" / "strips"
MANIFEST = ROOT / "data" / "gt" / "formula_manifest.json"

TAG_H = 26
MAXW = 1800
GAP = 10


def build_strip(ids: list[str], out_name: str) -> str:
    imgs = []
    for fid in ids:
        p = FORMULA_DIR / f"{fid}.png"
        img = Image.open(p).convert("RGB")
        if img.width > MAXW:
            r = MAXW / img.width
            img = img.resize((MAXW, max(1, int(img.height * r))), Image.LANCZOS)
        imgs.append((fid, img))
    W = max(i.width for _, i in imgs) + 90
    H = sum(i.height + GAP for _, i in imgs) + TAG_H
    canvas = Image.new("RGB", (W, H), "white")
    draw = ImageDraw.Draw(canvas)
    y = 0
    slots = []
    for n, (fid, img) in enumerate(imgs, 1):
        label = f"[{n}]"
        draw.text((6, y + max(0, (img.height - TAG_H) // 2)), label, fill="red")
        canvas.paste(img, (60, y))
        slots.append({"slot": n, "formula_id": fid, "y0": y, "y1": y + img.height})
        y += img.height + GAP
    out = OUT_DIR / out_name
    canvas.save(out)
    meta = out.with_suffix(".json")
    meta.write_text(json.dumps(slots, ensure_ascii=False, indent=1), encoding="utf-8")
    return str(out)


if __name__ == "__main__":
    ids = sys.argv[1:-1]
    name = sys.argv[-1]
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    print(build_strip(ids, name))
