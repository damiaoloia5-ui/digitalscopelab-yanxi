"""D2 benchmark runner: formula-only recognition on the 465 GT-region crops.

Runs PaddleOCR FormulaRecognition (PP-FormulaNet) over every crop in
data/formulas/*.png and writes results/paddle/formula_crops.json with
per-crop LaTeX + timing.
"""

from __future__ import annotations

import argparse
import json
import sys
import time
from pathlib import Path

import psutil

ROOT = Path(__file__).resolve().parents[2]
CROPS = sorted((ROOT / "data" / "formulas").glob("*.png"))
OUT_DIR = ROOT / "results" / "paddle"

sys.path.insert(0, str(Path(__file__).parent))
from run_paddle import enable_cuda_from_torch  # noqa: E402


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--device", default=None, choices=["gpu", "cpu"])
    ap.add_argument("--model", default=None, help="PP-FormulaNet-L / PP-FormulaNet-S / UniMERNet")
    ap.add_argument("--limit", type=int, default=0)
    args = ap.parse_args()

    enable_cuda_from_torch()
    import paddle

    device = args.device or ("gpu" if paddle.device.is_compiled_with_cuda() else "cpu")

    from paddleocr import FormulaRecognition

    t0 = time.perf_counter()
    kwargs = {"device": device}
    if args.model:
        kwargs["model_name"] = args.model
    pipeline = FormulaRecognition(**kwargs)
    init_s = time.perf_counter() - t0

    crops = CROPS[: args.limit] if args.limit else CROPS
    proc = psutil.Process()
    peak = 0.0
    results = []
    t_all = time.perf_counter()
    for crop in crops:
        t1 = time.perf_counter()
        try:
            out = pipeline.predict(str(crop))
            latex = ""
            for o in out:
                payload = o.json.get("res", o.json)
                latex = payload.get("rec_formula", "")
        except Exception as e:  # noqa: BLE001
            latex = f"__ERROR__ {e}"
        dt = time.perf_counter() - t1
        peak = max(peak, proc.memory_info().rss / 1e6)
        results.append(
            {"formula_id": crop.stem, "latex": latex, "seconds": round(dt, 3)}
        )
        print(f"{crop.stem}: {dt:.2f}s", flush=True)
    total_s = time.perf_counter() - t_all

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    meta = {
        "engine": f"PaddleOCR FormulaRecognition({args.model or 'default'})",
        "device": device,
        "init_seconds": round(init_s, 2),
        "total_seconds": round(total_s, 2),
        "n_crops": len(crops),
        "sec_per_crop_avg": round(total_s / max(1, len(crops)), 3),
        "peak_rss_mb": round(peak, 1),
    }
    (OUT_DIR / "formula_crops.json").write_text(
        json.dumps({"meta": meta, "results": results}, ensure_ascii=False), encoding="utf-8"
    )
    print(json.dumps(meta, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
