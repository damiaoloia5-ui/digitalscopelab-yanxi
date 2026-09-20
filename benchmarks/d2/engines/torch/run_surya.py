"""D2 benchmark runner: Surya OCR (GPU) third baseline.

Surya 0.17 foundation recognition emits markup text where inline formulas
appear as <math>...</math>. We split each line into text parts and formula
blocks so evaluate.py can score both. The 0.17 layout module was unstable in
our environment (whole-page single region) and is NOT used; region-level
layout is only compared via Paddle.
"""

from __future__ import annotations

import json
import platform
import re
import sys
import time
from pathlib import Path

import psutil
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
PAGES = sorted((ROOT / "data" / "pages").glob("*.png"))
OUT_DIR = ROOT / "results" / "surya"

MATH_RE = re.compile(r"<math>(.*?)</math>", re.S)
TAG_RE = re.compile(r"</?[a-z]+>")


def split_line(text: str, bbox: list) -> list[dict]:
    blocks: list[dict] = []
    pos = 0
    for m in MATH_RE.finditer(text):
        if m.start() > pos:
            plain = TAG_RE.sub("", text[pos : m.start()]).strip()
            if plain:
                blocks.append({"label": "text", "content": plain, "bbox": bbox})
        blocks.append({"label": "formula", "content": m.group(1).strip(), "bbox": bbox})
        pos = m.end()
    plain = TAG_RE.sub("", text[pos:]).strip()
    if plain:
        blocks.append({"label": "text", "content": plain, "bbox": bbox})
    return blocks


def main() -> None:
    import torch
    from surya.detection import DetectionPredictor
    from surya.foundation import FoundationPredictor
    from surya.recognition import RecognitionPredictor

    device = "cuda" if torch.cuda.is_available() else "cpu"
    t0 = time.perf_counter()
    fp = FoundationPredictor(device=device)
    det = DetectionPredictor()
    rec = RecognitionPredictor(fp)
    init_s = time.perf_counter() - t0
    if device == "cuda":
        torch.cuda.reset_peak_memory_stats()
    proc = psutil.Process()
    peak = 0.0
    results = []
    t_all = time.perf_counter()
    for page in PAGES:
        img = Image.open(page).convert("RGB")
        t1 = time.perf_counter()
        ocr = rec([img], det_predictor=det)[0]
        dt = time.perf_counter() - t1
        peak = max(peak, proc.memory_info().rss / 1e6)
        blocks = []
        for tl in ocr.text_lines:
            b = tl.bbox
            if b and isinstance(b[0], (int, float)):
                bbox = list(b)
            elif b and len(b) == 4:
                bbox = [b[0][0], b[0][1], b[2][0], b[2][1]]
            else:
                bbox = [0, 0, 0, 0]
            blocks.extend(split_line(tl.text, bbox))
        results.append(
            {"page_id": page.stem, "seconds": round(dt, 3), "n_blocks": len(blocks), "blocks": blocks}
        )
        print(f"{page.stem}: {dt:.2f}s {len(blocks)} blocks", flush=True)
    total_s = time.perf_counter() - t_all
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    meta = {
        "engine": "Surya (detection + foundation recognition, math-markup)",
        "surya_version": __import__("importlib.metadata", fromlist=["version"]).version("surya-ocr"),
        "torch_version": torch.__version__,
        "device": device,
        "gpu": torch.cuda.get_device_name(0) if device == "cuda" else None,
        "init_seconds": round(init_s, 2),
        "total_seconds": round(total_s, 2),
        "n_pages": len(PAGES),
        "peak_rss_mb": round(peak, 1),
        "peak_vram_mb": round(torch.cuda.max_memory_allocated() / 1e6, 1) if device == "cuda" else None,
        "python": sys.version.split()[0],
        "os": platform.platform(),
        "note": "0.17 layout 模块在本环境输出异常（整页单区域），未纳入评测；公式来自行内 <math> 标记",
    }
    (OUT_DIR / "pages_structure.json").write_text(
        json.dumps({"meta": meta, "pages": results}, ensure_ascii=False), encoding="utf-8"
    )
    print(json.dumps(meta, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
