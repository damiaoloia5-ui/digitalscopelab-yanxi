"""Gateway 接口骨架测试（Phase 0：模型校验 + 抽象约束）。"""

from __future__ import annotations

import pytest
from pydantic import ValidationError

from app.gateway import (
    AIModelGateway,
    AIProvider,
    ChatMessage,
    ChatRequest,
    ChatResult,
    EmbedRequest,
    EmbedResult,
    Usage,
)


def test_chat_request_requires_purpose() -> None:
    with pytest.raises(ValidationError):
        ChatRequest(messages=[ChatMessage(role="user", content="hi")])  # type: ignore[call-arg]


def test_chat_result_defaults() -> None:
    result = ChatResult(content="ok", provider="stub", model="m-1")
    assert result.structured is None
    assert result.usage == Usage()


def test_abstract_types_cannot_be_instantiated() -> None:
    with pytest.raises(TypeError):
        AIProvider()  # type: ignore[abstract]
    with pytest.raises(TypeError):
        AIModelGateway()  # type: ignore[abstract]


def test_embed_models_roundtrip() -> None:
    req = EmbedRequest(texts=["题目一", "题目二"])
    result = EmbedResult(vectors=[[0.1, 0.2], [0.3, 0.4]], provider="stub", model="e-1", dim=2)
    assert len(req.texts) == len(result.vectors) == 2
