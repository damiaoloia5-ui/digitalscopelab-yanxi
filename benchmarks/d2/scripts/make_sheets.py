"""生成公式区域标注拼图（contact sheet）：每行 N 个裁剪图 + 编号，供人工标注 GT。"""

from __future__ import annotations

import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
FORMULAS = ROOT / "data" / "formulas"
GT = ROOT / "data" / "gt"
SHEETS = ROOT / "data" / "gt" / "sheets"

COLS = 4
CELL_W, CELL_H = 620, 150
SCALE = 2.0


def try_font(size: int) -> ImageFont.FreeTypeFont | ImageFont.ImageFont:
    for name in ("C:/Windows/Fonts/consola.ttf", "C:/Windows/Fonts/arial.ttf"):
        if Path(name).exists():
            return ImageFont.truetype(name, size)
    return ImageFont.load_default()


def main(filter_prefix: str) -> None:
    SHEETS.mkdir(parents=True, exist_ok=True)
    with open(GT / "formula_manifest.json", encoding="utf-8") as fh:
        manifest = [m for m in json.load(fh) if m["formula_id"].startswith(filter_prefix)]
    font = try_font(16)
    rows = (len(manifest) + COLS - 1) // COLS
    sheet = Image.new("RGB", (COLS * CELL_W, rows * CELL_H), "white")
    draw = ImageDraw.Draw(sheet)
    for idx, m in enumerate(manifest):
        r, c = divmod(idx, COLS)
        x0, y0 = c * CELL_W, r * CELL_H
        draw.rectangle([x0, y0, x0 + CELL_W - 1, y0 + CELL_H - 1], outline="#cccccc")
        draw.text((x0 + 8, y0 + 6), m["formula_id"], fill="#c0392b", font=font)
        img = Image.open(FORMULAS / f"{m['formula_id']}.png")
        ratio = min((CELL_W - 40) / img.width, (CELL_H - 50) / img.height, SCALE)
        if ratio < 0.25:
            ratio = 0.25
        img = img.resize((int(img.width * ratio), int(img.height * ratio)))
        sheet.paste(img, (x0 + 20, y0 + 34))
    out = SHEETS / f"sheet_{filter_prefix.rstrip('_')}.png"
    sheet.save(out)
    print(f"{out.name}: {len(manifest)} 项")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "")
