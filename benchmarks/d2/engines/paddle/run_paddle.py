"""D2 benchmark runner: PaddleOCR PP-StructureV3 (page-level OCR+layout+formula).

Outputs one JSON per run under benchmarks/d2/results/paddle/:
  pages_structure.json : per-page blocks (label/content/bbox) + timing
Mode:
  python run_paddle.py [--device gpu|cpu] [--limit N]
GPU note: paddle Windows wheels need CUDA/cuDNN DLLs; we add torch/lib (cu126)
to the DLL search path when available, else fall back to CPU.
"""

from __future__ import annotations

import argparse
import json
import platform
import sys
import threading
import time
from pathlib import Path

import psutil

ROOT = Path(__file__).resolve().parents[2]  # benchmarks/d2
PAGES = sorted((ROOT / "data" / "pages").glob("*.png"))
OUT_DIR = ROOT / "results" / "paddle"


def enable_cuda_from_torch() -> str:
    """Point Windows DLL search at a CUDA-flavored torch install if present."""
    torch_libs = [
        p
        for p in [
            Path(__file__).resolve().parent.parent / "torch" / ".venv" / "Lib" / "site-packages" / "torch" / "lib",
        ]
        if p.exists()
    ]
    if not torch_libs:
        return "no_torch_lib"
    import os

    for lib in torch_libs:
        os.add_dll_directory(str(lib))
        os.environ["PATH"] = str(lib) + os.pathsep + os.environ.get("PATH", "")
    return "torch_lib_dlls_added"


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--device", default=None, choices=["gpu", "cpu"])
    ap.add_argument("--limit", type=int, default=0)
    args = ap.parse_args()

    dll_note = enable_cuda_from_torch()

    import paddle

    device = args.device
    if device is None:
        device = "gpu" if paddle.device.is_compiled_with_cuda() else "cpu"
    if device == "gpu" and not paddle.device.is_compiled_with_cuda():
        device = "cpu"

    from paddleocr import PPStructureV3

    peak = {"rss_mb": 0.0}
    stop = threading.Event()

    def sample() -> None:
        proc = psutil.Process()
        while not stop.is_set():
            peak["rss_mb"] = max(peak["rss_mb"], proc.memory_info().rss / 1e6)
            time.sleep(0.3)

    t0 = time.perf_counter()
    pipeline = PPStructureV3(
        device=device,
        use_doc_orientation_classify=False,
        use_doc_unwarping=False,
        use_textline_orientation=False,
        **({"enable_mkldnn": False} if device == "cpu" else {}),
    )
    init_s = time.perf_counter() - t0

    sampler = threading.Thread(target=sample, daemon=True)
    sampler.start()

    pages = PAGES[: args.limit] if args.limit else PAGES
    results = []
    t_all0 = time.perf_counter()
    for page in pages:
        t1 = time.perf_counter()
        outs = pipeline.predict(str(page))
        dt = time.perf_counter() - t1
        blocks = []
        for out in outs:
            payload = out.json.get("res", out.json)
            for blk in payload["parsing_res_list"]:
                blocks.append(
                    {
                        "label": blk.get("block_label"),
                        "content": blk.get("block_content"),
                        "bbox": blk.get("block_bbox"),
                    }
                )
        results.append(
            {
                "page_id": page.stem,
                "seconds": round(dt, 3),
                "n_blocks": len(blocks),
                "blocks": blocks,
            }
        )
        print(f"{page.stem}: {dt:.2f}s {len(blocks)} blocks", flush=True)
    total_s = time.perf_counter() - t_all0
    stop.set()

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    meta = {
        "engine": "PaddleOCR PP-StructureV3",
        "paddleocr_version": __import__("paddleocr").__version__,
        "paddle_version": paddle.__version__,
        "device": device,
        "cuda_dll_source": dll_note,
        "init_seconds": round(init_s, 2),
        "total_seconds": round(total_s, 2),
        "n_pages": len(pages),
        "peak_rss_mb": round(peak["rss_mb"], 1),
        "python": sys.version.split()[0],
        "os": platform.platform(),
        "cpu": platform.processor(),
    }
    (OUT_DIR / "pages_structure.json").write_text(
        json.dumps({"meta": meta, "pages": results}, ensure_ascii=False), encoding="utf-8"
    )
    print(json.dumps(meta, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
