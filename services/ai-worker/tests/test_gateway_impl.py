"""Gateway 实现单测（48.P8：路由 / 降级 / 预算熔断 / 缓存命中）。

全部内存实现（无 DB/Redis/网络）——D1 决策前 Gateway 逻辑可完整验证。
"""

from __future__ import annotations

import pytest

from app.gateway import (
    BudgetExceeded,
    ChatMessage,
    ChatRequest,
    DefaultAIModelGateway,
    MemoryCacheStore,
    MemoryLogRepository,
    MockProvider,
    RouteDecision,
    RouteRepository,
    route,
)

SCHEMA = {
    "type": "object",
    "required": ["label", "confidence"],
    "properties": {
        "label": {"type": "string"},
        "confidence": {"type": "number"},
    },
}


def _req(purpose: str = "ANNOTATE_KP") -> ChatRequest:
    return ChatRequest(
        purpose=purpose,
        messages=[ChatMessage(role="user", content="标一个知识点")],
        response_schema=SCHEMA,
    )


@pytest.mark.anyio
async def test_route_whitelist_and_default() -> None:
    assert route("ANNOTATE_KP") is not None
    assert route("NOT_IN_WHITELIST") is None
    d = route("LEARN_EXPLAIN")
    assert d is not None and d.provider == "mock" and d.source == "default"
    # 未知用途在网关层被拒（白名单语义 23.2）
    gw = DefaultAIModelGateway()
    forbidden = ChatRequest(purpose="FORBIDDEN", messages=[ChatMessage(role="user", content="x")])
    from app.gateway.errors import AiUnknownPurposeError

    with pytest.raises(AiUnknownPurposeError):
        await gw.chat(forbidden)


@pytest.mark.anyio
async def test_mock_schema_conformance_and_cache_hit() -> None:
    cache = MemoryCacheStore()
    logs = MemoryLogRepository()
    gw = DefaultAIModelGateway(cache=cache, log_repo=logs)
    r1 = await gw.chat(_req())
    assert r1.structured is not None
    assert set(r1.structured) >= {"label", "confidence"}
    assert r1.provider == "mock"
    # 缓存命中：同请求第二次 → 同结果 + CACHE_HIT 日志 + 0 成本
    r2 = await gw.chat(_req())
    assert r2.content == r1.content
    statuses = [e["status"] for e in logs.entries]
    assert statuses.count("OK") == 1 and statuses.count("CACHE_HIT") == 1
    # TTL=0 的用途不缓存
    logs3 = MemoryLogRepository()
    gw3 = DefaultAIModelGateway(log_repo=logs3)
    a = await gw3.chat(_req("LEARN_EXPLAIN"))
    b = await gw3.chat(_req("LEARN_EXPLAIN"))
    assert a.content == b.content  # Mock 确定性
    assert [e["status"] for e in logs3.entries] == ["OK", "OK"]


@pytest.mark.anyio
async def test_budget_breaker() -> None:
    class TightRepo(RouteRepository):
        def lookup(self, purpose: str) -> RouteDecision | None:
            return RouteDecision(
                purpose, "mock", "m", 0.0, 16, daily_budget_cents=1, cache_ttl_seconds=0
            )

    logs = MemoryLogRepository()
    logs.entries.append({"purpose": "ANNOTATE_KP", "cost_est_cents": 1})
    gw = DefaultAIModelGateway(route_repo=TightRepo(), log_repo=logs, cache=MemoryCacheStore())
    with pytest.raises(BudgetExceeded) as exc:
        await gw.chat(_req())
    assert exc.value.budget_cents == 1


@pytest.mark.anyio
async def test_fallback_chain_on_provider_error() -> None:
    class BrokenProvider(MockProvider):
        name = "broken"

        async def chat(self, request: ChatRequest):  # type: ignore[override]
            raise RuntimeError("provider down")

    class RouteRepo(RouteRepository):
        def lookup(self, purpose: str) -> RouteDecision | None:
            return RouteDecision(
                purpose, "broken", "m", 0.0, 16, None, 0, fallback_provider="mock"
            )

    from app.gateway import register

    register(BrokenProvider())
    logs = MemoryLogRepository()
    gw = DefaultAIModelGateway(route_repo=RouteRepo(), log_repo=logs, cache=MemoryCacheStore())
    r = await gw.chat(_req())
    assert r.provider == "mock"
    statuses = [e["status"] for e in logs.entries]
    assert statuses.count("PROVIDER_ERROR") == 3 and "FALLBACK" in statuses

    # 无 fallback 且重试耗尽 → 显式失败（不静默）
    class NoFallback(RouteRepository):
        def lookup(self, purpose: str) -> RouteDecision | None:
            return RouteDecision(purpose, "broken", "m")

    from app.gateway.errors import AiRetriesExhaustedError

    with pytest.raises(AiRetriesExhaustedError, match="重试耗尽"):
        await DefaultAIModelGateway(
            route_repo=NoFallback(), log_repo=MemoryLogRepository(), cache=MemoryCacheStore()
        ).chat(_req())


@pytest.mark.anyio
async def test_embed_deterministic() -> None:
    gw = DefaultAIModelGateway()
    from app.gateway import EmbedRequest

    r = await gw.embed(EmbedRequest(texts=["题干一", "题干二"]))
    assert len(r.vectors) == 2 and r.dim == 16
    r2 = await gw.embed(EmbedRequest(texts=["题干一", "题干二"]))
    assert r.vectors == r2.vectors
    assert r.vectors[0] != r.vectors[1]


@pytest.mark.anyio
async def test_timeout_wraps_slow_provider() -> None:
    import asyncio

    from app.gateway.providers import MockProvider

    class SlowProvider(MockProvider):
        name = "slow"

        async def chat(self, request):  # type: ignore[override]
            await asyncio.sleep(5)
            return await super().chat(request)

    from app.gateway import RouteDecision, RouteRepository, register

    register(SlowProvider())

    class SlowRepo(RouteRepository):
        def lookup(self, purpose: str) -> RouteDecision | None:
            return RouteDecision(purpose, "slow", "m", 0.0, 16, None, 0)

    logs = MemoryLogRepository()
    gw = DefaultAIModelGateway(
        route_repo=SlowRepo(), log_repo=logs, cache=MemoryCacheStore(), timeout_seconds=0.05
    )
    from app.gateway.errors import AiRetriesExhaustedError

    with pytest.raises(AiRetriesExhaustedError):
        await gw.chat(_req())
    assert [e["status"] for e in logs.entries] == ["TIMEOUT"] * 3


def test_circuit_breaker_states() -> None:
    from app.gateway import CircuitBreaker

    cb = CircuitBreaker(failure_threshold=3, open_seconds=0.4)
    assert cb.allow("p") and cb.state("p") == "CLOSED"
    for _ in range(3):
        cb.record_failure("p")
    assert not cb.allow("p") and cb.state("p") == "OPEN"
    import time

    time.sleep(0.5)
    assert cb.allow("p")  # 冷静期满放行探测
    cb.record_success("p")
    assert cb.state("p") == "CLOSED" and cb.allow("p")


@pytest.mark.anyio
async def test_circuit_open_fast_fails_to_fallback() -> None:
    from app.gateway import RouteDecision, RouteRepository, register

    class Repo(RouteRepository):
        def lookup(self, purpose: str) -> RouteDecision | None:
            return RouteDecision(purpose, "mock", "m", 0.0, 16, None, 0, fallback_provider="mock2")

    class AnotherMock(MockProvider):
        name = "mock2"

    register(AnotherMock())
    from app.gateway import CircuitBreaker

    cb = CircuitBreaker(failure_threshold=1)
    cb.record_failure("mock")  # 直接置于 OPEN
    logs = MemoryLogRepository()
    gw = DefaultAIModelGateway(
        route_repo=Repo(), log_repo=logs, cache=MemoryCacheStore(), breaker=cb
    )
    r = await gw.chat(_req())
    assert r.provider == "mock2"
    assert any(e["status"] == "CIRCUIT_OPEN" for e in logs.entries)
    assert any(e["status"] == "FALLBACK" for e in logs.entries)


def test_openai_compat_unconfigured_and_private_blocked() -> None:
    from app.gateway import OpenAICompatProvider

    p = OpenAICompatProvider()
    assert not p.configured
    # endpoint 校验：非 https 拒绝
    with pytest.raises(RuntimeError, match="https"):
        from app.gateway.providers import _validate_endpoint

        _validate_endpoint("http://api.example.com/v1")
