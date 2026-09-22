"""AI Model Gateway 包（计划书 23 章；Phase 8 实现路由/预算/缓存/日志）。"""

from app.gateway.base import (
    AIModelGateway,
    AIProvider,
    ChatMessage,
    ChatRequest,
    ChatResult,
    EmbedRequest,
    EmbedResult,
    Usage,
)
from app.gateway.breaker import CircuitBreaker
from app.gateway.errors import (
    AiCircuitOpenError,
    AiError,
    AiProviderNotConfigured,
    AiRetriesExhaustedError,
    AiSchemaInvalidError,
    AiTimeoutError,
    AiUnknownPurposeError,
)
from app.gateway.gateway import (
    BudgetExceeded,
    DefaultAIModelGateway,
    MemoryCacheStore,
    MemoryLogRepository,
)
from app.gateway.providers import MockProvider, OpenAICompatProvider, register, resolve
from app.gateway.router import DbRouteRepository, RouteDecision, RouteRepository, route

__all__ = [
    "CircuitBreaker",
    "AiCircuitOpenError",
    "AiError",
    "AiProviderNotConfigured",
    "AiRetriesExhaustedError",
    "AiSchemaInvalidError",
    "AiTimeoutError",
    "AiUnknownPurposeError",
    "AIModelGateway",
    "AIProvider",
    "ChatMessage",
    "ChatRequest",
    "ChatResult",
    "EmbedRequest",
    "EmbedResult",
    "Usage",
    "BudgetExceeded",
    "DefaultAIModelGateway",
    "MemoryCacheStore",
    "MemoryLogRepository",
    "MockProvider",
    "OpenAICompatProvider",
    "RouteDecision",
    "RouteRepository",
    "DbRouteRepository",
    "register",
    "resolve",
    "route",
]
