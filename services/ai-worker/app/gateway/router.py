"""路由层（计划书 23.4）：purpose → provider/model/参数/预算/缓存策略。

数据源：ai_model_route 表（V720）；无 DB/未配置时回落到内置默认（MOCK）——
开发/测试环境零外部依赖即可跑通 Gateway 逻辑（D1 决策前的接口+Mock 形态）。
"""

from __future__ import annotations

from dataclasses import dataclass


@dataclass(frozen=True)
class RouteDecision:
    """一次路由决策（所有字段可追溯：为什么用了这个模型）。"""

    purpose: str
    provider: str
    model: str
    temperature: float | None = None
    max_output_tokens: int | None = None
    daily_budget_cents: int | None = None
    cache_ttl_seconds: int = 0
    fallback_provider: str | None = None
    source: str = "default"  # db / default


_DEFAULT_ROUTES: dict[str, RouteDecision] = {
    # D1 未决前的默认路由：全部指向 MOCK（零外呼）。厂商接入后改 ai_model_route 表即可。
    "ANNOTATE_KP": RouteDecision(
        "ANNOTATE_KP", "mock", "mock-annotate", 0.0, 1024, 500, 86400, source="default"
    ),
    "LEARN_EXPLAIN": RouteDecision(
        "LEARN_EXPLAIN", "mock", "mock-explain", 0.3, 2048, 300, 0, source="default"
    ),
    "WRONG_REASON_SUGGEST": RouteDecision(
        "WRONG_REASON_SUGGEST", "mock", "mock-suggest", 0.0, 512, 300, 86400, source="default"
    ),
    "EXPLANATION_DRAFT": RouteDecision(
        "EXPLANATION_DRAFT", "mock", "mock-draft", 0.2, 4096, 1000, 0, source="default"
    ),
    "SUBJECTIVE_GRADE": RouteDecision(
        "SUBJECTIVE_GRADE", "mock", "mock-grade", 0.0, 2048, 500, 0, source="default"
    ),
    "FILL_BLANK_JUDGE": RouteDecision(
        "FILL_BLANK_JUDGE", "mock", "mock-judge", 0.0, 256, 200, 86400, source="default"
    ),
    "VARIANT_GENERATE": RouteDecision(
        "VARIANT_GENERATE", "mock", "mock-variant", 0.4, 4096, 100, 0, source="default"
    ),
    "EMBED_QUESTION": RouteDecision(
        "EMBED_QUESTION", "mock", "mock-embed", None, None, 100, 86400, source="default"
    ),
    "ANNOTATE_PATTERN": RouteDecision(
        "ANNOTATE_PATTERN", "mock", "mock-pattern", 0.0, 512, 300, 86400, source="default"
    ),
}


class RouteRepository:
    """路由表读取（DB 实现 + 内存实现供测试）。"""

    def lookup(self, purpose: str) -> RouteDecision | None:
        return _DEFAULT_ROUTES.get(purpose)


class DbRouteRepository(RouteRepository):
    """ai_model_route 表读取（缺失/未建时回落默认路由，不阻断）。"""

    def __init__(self, query_fn) -> None:  # query_fn: (sql, params) -> list[dict]
        self._query = query_fn

    def lookup(self, purpose: str) -> RouteDecision | None:
        try:
            rows = self._query(
                "SELECT purpose, provider, model, temperature, max_output_tokens, "
                "daily_budget_cents, cache_ttl_seconds, fallback_provider, is_active "
                "FROM ai_model_route WHERE purpose=%s AND is_active=1",
                (purpose,),
            )
        except Exception:
            return _DEFAULT_ROUTES.get(purpose)
        if not rows:
            return _DEFAULT_ROUTES.get(purpose)
        r = rows[0]
        return RouteDecision(
            purpose=purpose,
            provider=str(r["provider"]),
            model=str(r["model"]),
            temperature=float(r["temperature"]) if r.get("temperature") is not None else None,
            max_output_tokens=(
                int(r["max_output_tokens"]) if r.get("max_output_tokens") is not None else None
            ),
            daily_budget_cents=(
                int(r["daily_budget_cents"]) if r.get("daily_budget_cents") is not None else None
            ),
            cache_ttl_seconds=int(r.get("cache_ttl_seconds") or 0),
            fallback_provider=r.get("fallback_provider"),
            source="db",
        )


def route(purpose: str, repo: RouteRepository | None = None) -> RouteDecision | None:
    """按 purpose 决策路由；未知用途返回 None（调用方拒绝——白名单语义）。"""
    if repo is None:
        repo = RouteRepository()
    return repo.lookup(purpose)
