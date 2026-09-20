"""Stage formula crops / strips to an ASCII temp path for CDN upload.

The Read-to-CDN pipeline serves objects whose key contains non-ASCII path
segments unreliably (observed collisions). Staging bordered copies under a
pure-ASCII directory gives every file a unique, clean key. The 2px border
also changes the bytes so the harness content-dedup cannot resolve to a
previously uploaded (broken-key) object.
"""

from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
STAGE = Path(r"C:\Users\Lenovo\AppData\Local\Temp\yanxi_gt")


def stage(src: Path, name: str) -> Path:
    img = Image.open(src).convert("RGB")
    out = Image.new("RGB", (img.width + 4, img.height + 4), "black")
    out.paste(img, (2, 2))
    STAGE.mkdir(parents=True, exist_ok=True)
    dst = STAGE / name
    out.save(dst)
    return dst


if __name__ == "__main__":
    for arg in sys.argv[1:]:
        src = Path(arg)
        print(stage(ROOT / src, src.name))
