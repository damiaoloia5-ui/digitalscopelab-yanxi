"""统一网关实现（计划书 23.4）：路由 → 预算 → 缓存 → Provider → Schema 校验重试 → 日志。

依赖注入：路由仓库/调用日志/缓存全部为可替换接口（生产=MySQL/Redis；测试=内存实现）——
Gateway 单测覆盖 48.P8 要求的四类行为：路由 / 降级 / 预算熔断 / 缓存命中。
"""

from __future__ import annotations

import hashlib
import json
import time
from typing import Protocol

from .base import AIModelGateway, ChatRequest, ChatResult, EmbedRequest, EmbedResult
from .providers import MockProvider, resolve
from .router import RouteDecision, RouteRepository
from .router import route as route_lookup


class BudgetExceeded(Exception):
    """按用途日预算熔断（23.4：超限降级或排队——由调用方决定）。"""

    def __init__(self, purpose: str, spent_cents: int, budget_cents: int) -> None:
        super().__init__(f"用途 {purpose} 当日预算已用 {spent_cents}/{budget_cents} 分")
        self.purpose = purpose
        self.spent_cents = spent_cents
        self.budget_cents = budget_cents


class LogRepository(Protocol):
    def record(self, entry: dict) -> None: ...

    def today_cost_cents(self, purpose: str) -> int: ...


class CacheStore(Protocol):
    def get(self, key: str) -> str | None: ...

    def put(self, key: str, value: str, ttl_seconds: int) -> None: ...


class MemoryLogRepository:
    """内存调用日志（测试/无 DB 环境）。"""

    def __init__(self) -> None:
        self.entries: list[dict] = []

    def record(self, entry: dict) -> None:
        self.entries.append(entry)

    def today_cost_cents(self, purpose: str) -> int:
        return sum(
            int(e.get("cost_est_cents") or 0) for e in self.entries if e.get("purpose") == purpose
        )


class MemoryCacheStore:
    def __init__(self) -> None:
        self._data: dict[str, str] = {}

    def get(self, key: str) -> str | None:
        return self._data.get(key)

    def put(self, key: str, value: str, ttl_seconds: int) -> None:
        self._data[key] = value


def _request_hash(request: ChatRequest) -> str:
    payload = json.dumps(
        {
            "purpose": request.purpose,
            "messages": [m.model_dump() for m in request.messages],
            "schema": request.response_schema,
        },
        ensure_ascii=False,
        sort_keys=True,
    )
    return hashlib.sha256(payload.encode("utf-8")).hexdigest()


def _validate_schema(value: object, schema: dict) -> list[str]:
    """最小 Schema 校验（required/类型/枚举）——足够 Mock 与网关自检；
    厂商接入后换 jsonschema 库全量校验。"""
    errors: list[str] = []
    if not isinstance(value, dict):
        return ["顶层必须是对象"]
    for key in schema.get("required") or []:
        if key not in value:
            errors.append(f"缺少必填字段 {key}")
    for key, val in value.items():
        sub = (schema.get("properties") or {}).get(key)
        if sub is None:
            continue
        expected = sub.get("type")
        type_ok = {
            "string": isinstance(val, str),
            "integer": isinstance(val, int) and not isinstance(val, bool),
            "number": isinstance(val, (int, float)) and not isinstance(val, bool),
            "boolean": isinstance(val, bool),
            "array": isinstance(val, list),
            "object": isinstance(val, dict),
        }.get(expected, True)
        if not type_ok:
            errors.append(f"字段 {key} 类型应为 {expected}")
        if "enum" in sub and val not in sub["enum"]:
            errors.append(f"字段 {key} 不在枚举内")
    return errors


class DefaultAIModelGateway(AIModelGateway):
    def __init__(
        self,
        route_repo: RouteRepository | None = None,
        log_repo: LogRepository | None = None,
        cache: CacheStore | None = None,
    ) -> None:
        self.route_repo = route_repo
        self.log_repo = log_repo or MemoryLogRepository()
        self.cache = cache or MemoryCacheStore()

    async def chat(self, request: ChatRequest) -> ChatResult:
        decision = route_lookup(request.purpose, self.route_repo)
        if decision is None:
            raise ValueError(f"未登记的 AI 用途：{request.purpose}（白名单语义，23.2）")

        # 预算熔断（调用方捕获 BudgetExceeded → 降级/排队）
        if decision.daily_budget_cents is not None:
            spent = self.log_repo.today_cost_cents(request.purpose)
            if spent >= decision.daily_budget_cents:
                raise BudgetExceeded(request.purpose, spent, decision.daily_budget_cents)

        # request_hash 幂等缓存（标注/判定类直接命中——23.4 成本控制②）
        cache_key = f"ai:chat:{_request_hash(request)}"
        if decision.cache_ttl_seconds > 0:
            hit = self.cache.get(cache_key)
            if hit is not None:
                cached = json.loads(hit)
                cached["cache_hit"] = True
                base = self._log_base(request, decision)
                self.log_repo.record({**base, "status": "CACHE_HIT", "cost_est_cents": 0})
                fields = ChatResult.model_fields
                return ChatResult(**{k: v for k, v in cached.items() if k in fields})

        # Schema 校验失败带错误重试 ≤2（23.4 可靠性）
        provider = resolve(decision.provider)
        last_error: str | None = None
        for attempt in range(3):
            started = time.monotonic()
            try:
                result = await provider.chat(request)
                if request.response_schema is not None:
                    errors = _validate_schema(result.structured, request.response_schema)
                    if errors:
                        last_error = ";".join(errors)
                        self.log_repo.record(
                            {
                                **self._log_base(request, decision),
                                "status": "SCHEMA_INVALID",
                                "attempt": attempt + 1,
                                "error": last_error,
                                "cost_est_cents": 0,
                            }
                        )
                        continue
                latency_ms = int((time.monotonic() - started) * 1000)
                cost_cents = 0  # Mock/未接厂商；真实接入后按模型单价表计算
                self.log_repo.record(
                    {
                        **self._log_base(request, decision),
                        "status": "OK",
                        "latency_ms": latency_ms,
                        "in_tokens": result.usage.input_tokens,
                        "out_tokens": result.usage.output_tokens,
                        "cost_est_cents": cost_cents,
                        "request_hash": cache_key,
                    }
                )
                if decision.cache_ttl_seconds > 0:
                    self.cache.put(
                        cache_key,
                        result.model_dump_json(),
                        decision.cache_ttl_seconds,
                    )
                return result
            except BudgetExceeded:
                raise
            except Exception as exc:  # noqa: BLE001 - 网关层必须记录全部失败再降级
                last_error = str(exc)
                self.log_repo.record(
                    {
                        **self._log_base(request, decision),
                        "status": "PROVIDER_ERROR",
                        "attempt": attempt + 1,
                        "error": last_error[:200],
                        "cost_est_cents": 0,
                    }
                )
        # 降级链：路由 fallback_provider → 兜底 MOCK（保证链路可用性，日志留痕）
        if decision.fallback_provider and decision.fallback_provider != decision.provider:
            fallback = resolve(decision.fallback_provider)
            result = await fallback.chat(request)
            self.log_repo.record(
                {**self._log_base(request, decision), "status": "FALLBACK", "cost_est_cents": 0}
            )
            return result
        raise RuntimeError(f"AI 调用失败（重试耗尽）：{last_error}")

    async def embed(self, request: EmbedRequest) -> EmbedResult:
        decision = route_lookup("EMBED_QUESTION", self.route_repo)
        if decision is None:
            raise ValueError("未登记的向量化用途")
        provider = resolve(decision.provider)
        if isinstance(provider, MockProvider):
            return await provider.embed(request)
        # OpenAICompatProvider.embed(model=...) 关键字注入路由模型
        return await provider.embed(request)  # type: ignore[call-arg]

    @staticmethod
    def _log_base(request: ChatRequest, decision: RouteDecision) -> dict:
        return {
            "purpose": request.purpose,
            "provider": decision.provider,
            "model": decision.model,
            "route_source": decision.source,
        }


GATEWAY = DefaultAIModelGateway()
