"""KaTeX 批量校验（node 子进程；渲染通过≠公式正确 —— 仅语法合法性）。"""

from __future__ import annotations

import json
import os
import subprocess
import tempfile

from app import config


def check_batch(items: list[dict]) -> dict:
    """items: [{id, latex}] → {results:[{id, ok, error}], ok, total}。"""
    if not items:
        return {"results": [], "ok": 0, "total": 0}
    with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8") as fh:
        json.dump(items, fh, ensure_ascii=False)
        path = fh.name
    try:
        out = subprocess.run(
            ["node", config.KATEX_NODE_SCRIPT, path],
            capture_output=True,
            text=True,
            timeout=120,
            check=True,
        )
        return json.loads(out.stdout)
    finally:
        os.unlink(path)
