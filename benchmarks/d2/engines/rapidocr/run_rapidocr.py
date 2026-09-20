"""D2 benchmark runner: RapidOCR (ONNX CPU) lightweight baseline.

Emits the same pages_structure.json schema as the Paddle runner so
evaluate.py can score both identically. RapidOCR has no formula mode;
formula regions fall through to its text detector (this is exactly the
"plain OCR baseline" the decision matrix needs).
"""

from __future__ import annotations

import json
import platform
import sys
import time
from pathlib import Path

import psutil

ROOT = Path(__file__).resolve().parents[2]
PAGES = sorted((ROOT / "data" / "pages").glob("*.png"))
OUT_DIR = ROOT / "results" / "rapidocr"


def main() -> None:
    from rapidocr_onnxruntime import RapidOCR

    t0 = time.perf_counter()
    eng = RapidOCR()
    init_s = time.perf_counter() - t0
    proc = psutil.Process()
    peak = 0.0
    results = []
    t_all = time.perf_counter()
    for page in PAGES:
        t1 = time.perf_counter()
        res, _ = eng(str(page))
        dt = time.perf_counter() - t1
        peak = max(peak, proc.memory_info().rss / 1e6)
        blocks = []
        if res:
            for box, text, score in res:
                xs = [p[0] for p in box]
                ys = [p[1] for p in box]
                blocks.append(
                    {
                        "label": "text",
                        "content": text,
                        "bbox": [min(xs), min(ys), max(xs), max(ys)],
                        "score": round(float(score), 3),
                    }
                )
        results.append(
            {"page_id": page.stem, "seconds": round(dt, 3), "n_blocks": len(blocks), "blocks": blocks}
        )
        print(f"{page.stem}: {dt:.2f}s {len(blocks)} lines", flush=True)
    total_s = time.perf_counter() - t_all
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    meta = {
        "engine": "RapidOCR (rapidocr-onnxruntime)",
        "device": "cpu",
        "init_seconds": round(init_s, 2),
        "total_seconds": round(total_s, 2),
        "n_pages": len(PAGES),
        "peak_rss_mb": round(peak, 1),
        "python": sys.version.split()[0],
        "os": platform.platform(),
    }
    (OUT_DIR / "pages_structure.json").write_text(
        json.dumps({"meta": meta, "pages": results}, ensure_ascii=False), encoding="utf-8"
    )
    print(json.dumps(meta, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
