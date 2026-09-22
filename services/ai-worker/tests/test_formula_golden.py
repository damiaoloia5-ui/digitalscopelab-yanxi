"""P7 公式金集测试（计划书 44.6）。

覆盖：
1. 数量与构造清单全覆盖（13 类 ≥200 条）；
2. KaTeX 全量可渲染（golden_check.mjs：renderToString 确定性 + htmlHash）；
3. 视觉 hash 快照：快照文件首次生成，此后比对——KaTeX 版本升级引起的渲染变化显式暴露；
4. round-trip：金集条目去除空白后重渲染 hash 不变（幂等）。
"""

import json
import subprocess
from pathlib import Path

from eval.formula_golden import GOLDEN

KATEX_DIR = Path(__file__).resolve().parents[1] / "app" / "katex"
SNAPSHOT = Path(__file__).resolve().parents[1] / "eval" / "formula_golden_snapshot.json"


def _run_golden(items: list[dict]) -> dict:
    import tempfile

    with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8") as f:
        json.dump(items, f, ensure_ascii=False)
        path = f.name
    out = subprocess.run(
        ["node", str(KATEX_DIR / "golden_check.mjs"), path],
        capture_output=True,
        text=True,
        check=True,
        cwd=str(KATEX_DIR),
    )
    return json.loads(out.stdout)


def test_golden_size_and_categories() -> None:
    assert len(GOLDEN) >= 200, f"金集不足 200：{len(GOLDEN)}"
    categories = {g["category"] for g in GOLDEN}
    required = {
        "sup_sub",
        "fraction",
        "radical",
        "limit",
        "integral",
        "summation",
        "product",
        "matrix",
        "determinant",
        "cases",
        "vector",
        "greek",
        "delimiters_special",
    }
    missing = required - categories
    assert not missing, f"构造清单缺失：{missing}"


def test_all_golden_render_in_katex() -> None:
    items = [{"id": i, "latex": g["latex"]} for i, g in enumerate(GOLDEN)]
    result = _run_golden(items)
    failed = [r for r in result["results"] if not r["ok"]]
    detail = [(GOLDEN[r["id"]]["category"], r["error"]) for r in failed[:5]]
    assert not failed, f"KaTeX 渲染失败 {len(failed)} 条：{detail}"
    assert result["ok"] == result["total"]


def test_visual_hash_snapshot() -> None:
    items = [{"id": i, "latex": g["latex"]} for i, g in enumerate(GOLDEN)]
    result = _run_golden(items)
    hashes = {str(r["id"]): r["htmlHash"] for r in result["results"]}
    if SNAPSHOT.exists():
        expected = json.loads(SNAPSHOT.read_text(encoding="utf-8"))
        changed = {k for k in hashes if expected.get(k) != hashes[k]}
        assert not changed, (
            f"渲染 hash 快照变化 {len(changed)} 条（KaTeX 版本或渲染行为变更，"
            f"需人工确认后删除快照重新生成）：{sorted(changed)[:5]}"
        )
    else:
        SNAPSHOT.write_text(json.dumps(hashes, indent=1), encoding="utf-8")


def test_roundtrip_whitespace_invariance() -> None:
    """空白归一化后渲染 hash 不变（LaTeX 空白无语义）。"""
    import re

    items = [
        {"id": i, "latex": re.sub(r"\s+", " ", g["latex"]).strip()}
        for i, g in enumerate(GOLDEN)
    ]
    result = _run_golden(items)
    snapshot = json.loads(SNAPSHOT.read_text(encoding="utf-8")) if SNAPSHOT.exists() else {}
    if not snapshot:
        return  # 快照尚未生成时由上一个测试负责
    diff = sum(
        1
        for r in result["results"]
        if snapshot.get(str(r["id"])) is not None and snapshot[str(r["id"])] != r["htmlHash"]
    )
    assert diff == 0, f"空白归一化后渲染变化 {diff} 条（不应有语义差异）"
