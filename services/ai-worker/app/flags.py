"""AI Feature Flags（用户指令 §二十三）。

默认全部关闭；未配置真实 Provider 时普通核心功能不受任何影响（§九/§十）。
读取顺序：op_config 表（ai.flag.<name>）> 环境变量（YANXI_AI_FLAG_<NAME>）> 默认 False。
"""

from __future__ import annotations

import os

# 细分开关（§二十三清单）
FLAG_NAMES = [
    "AI_ENABLED",
    "AI_EXPLANATION_ENABLED",
    "AI_TAGGING_ENABLED",
    "AI_VARIANT_ENABLED",
    "AI_GRADING_ENABLED",
    "VECTOR_SEARCH_ENABLED",
]

DEFAULTS = {name: False for name in FLAG_NAMES}

_query_fn = None  # 可注入的 DB 查询（(sql, params) -> list[dict]）；无 DB 时仅环境变量


def set_query_fn(fn) -> None:  # 测试/启动装配注入
    global _query_fn
    _query_fn = fn


def is_enabled(flag: str) -> bool:
    if flag not in FLAG_NAMES:
        raise KeyError(f"未登记的 flag：{flag}")
    env = os.environ.get(f"YANXI_AI_FLAG_{flag}", "")
    if env:
        return env in ("1", "true", "TRUE", "True")
    if _query_fn is not None:
        try:
            key = f"ai.flag.{flag}"
            rows = _query_fn("SELECT cfg_value FROM op_config WHERE cfg_key=%s", (key,))
            if rows and rows[0].get("cfg_value") in ("1", "true"):
                return True
            if rows:
                return False
        except Exception:
            pass  # 无 op_config 环境回落默认
    return DEFAULTS[flag]


def snapshot() -> dict[str, bool]:
    return {name: is_enabled(name) for name in FLAG_NAMES}


def real_provider_configured() -> bool:
    """是否存在已配置的非 mock Provider（endpoint+key 齐备）。

    生产环境 AI 功能的前置条件：未配置 → 业务层返回 AI_PROVIDER_NOT_CONFIGURED（§九）。
    """
    endpoint = os.environ.get("YANXI_LLM_ENDPOINT", "")
    api_key = os.environ.get("YANXI_LLM_API_KEY", "")
    return bool(endpoint and api_key)
