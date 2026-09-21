"""识别引擎适配层（ADR-0002 锁定路线）。

- PaddleOCR PP-StructureV3：版面/阅读序/表格/文本区域/公式区域（结构主引擎）
- RapidOCR：普通文本二次识别（交叉复核 / CPU fallback）
- PaddleOCR FormulaRecognition(PP-FormulaNet)：公式候选预填（绝非最终事实）
- KaTeX：LaTeX 结构校验（见 katex.py）

D2 实测要点沿用：CPU 需 enable_mkldnn=False（paddle 3.3 onednn bug）；
Windows GPU 需 CUDA DLL（经 torch/lib 注入，生产 Linux 不受影响）。
"""

from __future__ import annotations

import os
import re
from typing import Any

from app import config

_paddle_structure: Any = None
_paddle_formula: Any = None
_rapid: Any = None

ENGINE_INFO: dict[str, str] = {}


def _try_add_cuda_dlls() -> None:
    """Windows：向 DLL 搜索注入 CUDA 版 torch 的 lib（若存在）。"""
    here = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    candidates = [
        os.path.join(here, "..", "..", "benchmarks", "d2", "engines", "torch", ".venv", "Lib",
                     "site-packages", "torch", "lib"),
    ]
    for lib in candidates:
        if os.path.isdir(lib):
            os.add_dll_directory(lib)
            os.environ["PATH"] = lib + os.pathsep + os.environ.get("PATH", "")
            return


def get_structure():
    global _paddle_structure
    if _paddle_structure is None:
        if not config.ENABLE_PADDLE:
            raise RuntimeError("paddle disabled by config")
        _try_add_cuda_dlls()
        from paddleocr import PPStructureV3

        kwargs: dict[str, Any] = {"device": config.DEVICE,
                                  "use_doc_orientation_classify": False,
                                  "use_doc_unwarping": False,
                                  "use_textline_orientation": False}
        if config.DEVICE == "cpu":
            kwargs["enable_mkldnn"] = False
        _paddle_structure = PPStructureV3(**kwargs)
        import paddleocr

        ENGINE_INFO["structure"] = (
            f"PP-StructureV3@paddleocr-{paddleocr.__version__}({config.DEVICE})")
    return _paddle_structure


def get_formula():
    global _paddle_formula
    if _paddle_formula is None:
        if not config.ENABLE_FORMULA:
            raise RuntimeError("formula disabled by config")
        _try_add_cuda_dlls()
        from paddleocr import FormulaRecognition

        _paddle_formula = FormulaRecognition(device=config.DEVICE)
        import paddleocr

        ENGINE_INFO["formula"] = f"PP-FormulaNet@paddleocr-{paddleocr.__version__}({config.DEVICE})"
    return _paddle_formula


def get_rapid():
    global _rapid
    if _rapid is None:
        from rapidocr_onnxruntime import RapidOCR

        _rapid = RapidOCR()
        ENGINE_INFO["rapid"] = "rapidocr-onnxruntime(cpu)"
    return _rapid


def run_structure_page(image_path: str) -> list[dict]:
    """整页 PP-StructureV3 → 块列表（label/content/bbox，bbox 为像素 [x0,y0,x1,y1]）。"""
    outs = get_structure().predict(image_path)
    blocks = []
    for out in outs:
        payload = out.json.get("res", out.json)
        for blk in payload.get("parsing_res_list", []):
            blocks.append({
                "label": blk.get("block_label"),
                "content": blk.get("block_content"),
                "bbox": blk.get("block_bbox"),
            })
    return blocks


def run_formula_crop(image_path: str) -> str:
    """公式区域图 → LaTeX 候选（rec_formula；D2 实测字段）。"""
    outs = get_formula().predict(image_path)
    for o in outs:
        payload = o.json.get("res", o.json)
        return payload.get("rec_formula", "") or ""
    return ""


def run_rapid_page(image_path: str) -> list[dict]:
    """RapidOCR 二次识别（交叉复核）。"""
    res, _ = get_rapid()(image_path)
    lines = []
    if res:
        for box, text, score in res:
            xs = [p[0] for p in box]
            ys = [p[1] for p in box]
            lines.append({
                "text": text,
                "score": float(score),
                "bbox": [min(xs), min(ys), max(xs), max(ys)],
            })
    return lines


# ---------- PP 输出的规整 ----------

_MATH_NOISE = re.compile(
    r"\$|\\mathrm|\\mathbf|\\mathbb|\\scriptstyle|\\left|\\right|\\displaystyle"
    r"|\\,|\\;|\\!|\\quad|\\qquad|\\ |\\text(?=\{)"
)


def pp_text_plain(content: str) -> str:
    """PP 文本块内联数学 → 纯文本近似（与 D2 evaluate.lenient_text 同源）。"""
    return _MATH_NOISE.sub("", content or "").replace("{", "").replace("}", "")


def pp_inline_math(content: str) -> list[str]:
    """提取 PP 文本块中 $...$ 内联公式。"""
    import re as _re

    return _re.findall(r"\$([^$]+)\$", content or "")
