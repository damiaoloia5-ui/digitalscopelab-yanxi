"""AI Model Gateway 接口定义（Phase 0 骨架，实现自 Phase 8）。

设计约束（计划书 23 章）：
- 所有 AI 调用收敛到本网关，业务代码禁止直连厂商 SDK；
- 按 ``purpose`` 查路由配置决定模型与参数（如 FILL_BLANK_JUDGE→低成本模型，
  SUBJECTIVE_GRADE→强模型）；
- 结构化输出必须通过 JSON Schema 校验，失败带错误重试（<=2 次）；
- 全部调用记录 ai_call_log（用途/模型/token/成本/时延/request_hash）；
- 预算与用户配额在网关层统一熔断；request_hash 幂等缓存复用。
"""

from __future__ import annotations

from abc import ABC, abstractmethod
from typing import Any

from pydantic import BaseModel, ConfigDict, Field


class ChatMessage(BaseModel):
    """对话消息（role: system / user / assistant）。"""

    role: str
    content: str


class Usage(BaseModel):
    """token 用量（计入成本看板，计划书 23.4）。"""

    model_config = ConfigDict(frozen=True)

    input_tokens: int = 0
    output_tokens: int = 0


class ChatRequest(BaseModel):
    """对话请求。``purpose`` 为网关路由键，禁止由调用方指定具体模型。"""

    purpose: str = Field(
        description="用途路由键，如 OCR_VERIFY / ANNOTATE_KP / FILL_BLANK_JUDGE / SUBJECTIVE_GRADE"
    )
    messages: list[ChatMessage]
    response_schema: dict[str, Any] | None = Field(
        default=None, description="结构化输出 JSON Schema；提供时网关强制校验"
    )
    temperature: float | None = None
    max_output_tokens: int | None = None


class ChatResult(BaseModel):
    """对话结果：content 为文本；structured 为通过 Schema 校验的结构化输出。"""

    content: str
    structured: dict[str, Any] | None = None
    provider: str = Field(description="实际提供方，如 zhipu / dashscope / openai-compatible")
    model: str
    usage: Usage = Field(default_factory=Usage)


class EmbedRequest(BaseModel):
    """向量化请求（相似题聚类/检索召回，计划书 24 章）。"""

    texts: list[str]


class EmbedResult(BaseModel):
    vectors: list[list[float]]
    provider: str
    model: str
    dim: int


class AIProvider(ABC):
    """厂商适配器接口（Phase 8 起逐家实现；密钥仅从环境变量读取）。"""

    name: str

    @abstractmethod
    async def chat(self, request: ChatRequest) -> ChatResult:
        """对话补全（结构化输出由适配器保证 Schema 校验）。"""

    @abstractmethod
    async def embed(self, request: EmbedRequest) -> EmbedResult:
        """文本向量化。"""


class AIModelGateway(ABC):
    """统一网关接口：路由 → 适配器 → 预算/缓存/日志（Phase 8 实现）。"""

    @abstractmethod
    async def chat(self, request: ChatRequest) -> ChatResult:
        """按 purpose 路由到具体厂商并执行对话。"""

    @abstractmethod
    async def embed(self, request: EmbedRequest) -> EmbedResult:
        """按用途路由执行向量化。"""
