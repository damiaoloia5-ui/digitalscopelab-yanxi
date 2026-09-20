"""OpenAPI 契约静态校验（Phase 0 骨架级）。

校验 docs/api/openapi.yaml 的结构有效性：openapi 版本、info、paths 非空、
路径以 / 开头、健康检查端点存在。运行环境：services/ai-worker 的 uv 环境
（提供 pyyaml）。运行：uv run --frozen python ../../scripts/validate-openapi.py
"""

from __future__ import annotations

import sys
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parent.parent
SPEC = ROOT / "docs" / "api" / "openapi.yaml"

errors: list[str] = []


def check(condition: bool, message: str) -> None:
    if not condition:
        errors.append(message)


def main() -> int:
    if not SPEC.is_file():
        print(f"[FAIL] 契约文件不存在：{SPEC}")
        return 1

    raw = SPEC.read_text(encoding="utf-8")
    try:
        doc = yaml.safe_load(raw)
    except yaml.YAMLError as exc:  # noqa: PERF203
        print(f"[FAIL] YAML 解析失败：{exc}")
        return 1

    if not isinstance(doc, dict):
        print("[FAIL] 契约根节点不是映射")
        return 1

    openapi_ver = str(doc.get("openapi", ""))
    check(openapi_ver.startswith("3."), f"openapi 版本应为 3.x，实际：{openapi_ver!r}")

    info = doc.get("info")
    check(isinstance(info, dict), "缺少 info 或 info 非映射")
    if isinstance(info, dict):
        check(bool(info.get("title")), "info.title 缺失")
        check(bool(str(info.get("version", ""))), "info.version 缺失")

    servers = doc.get("servers")
    check(isinstance(servers, list) and len(servers) > 0, "servers 缺失或为空")

    paths = doc.get("paths")
    check(isinstance(paths, dict) and len(paths) > 0, "paths 缺失或为空")
    if isinstance(paths, dict):
        for path, item in paths.items():
            check(str(path).startswith("/"), f"非法路径（需以 / 开头）：{path}")
            check(isinstance(item, dict) and len(item) > 0, f"路径 {path} 无操作定义")

    check("/healthz" in (paths or {}), "缺少基础设施健康检查端点 /healthz")

    if errors:
        print("[FAIL] OpenAPI 契约校验未通过：")
        for e in errors:
            print(f"  - {e}")
        return 1

    n = len(paths or {})
    print(f"[PASS] OpenAPI 契约校验通过（{SPEC.relative_to(ROOT)}，{n} 个路径）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
