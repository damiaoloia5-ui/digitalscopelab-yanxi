"""Gateway 错误映射（用户指令 §二：Error Mapping 属 Gateway 必备能力）。

层次化异常：业务侧按类型决定降级/排队/提示——不把厂商异常裸抛给用户。
错误码与 Java 侧 ErrorCode 对齐（AI_PROVIDER_NOT_CONFIGURED 等），跨语言一致。
"""

from __future__ import annotations


class AiError(Exception):
    """基类：携带稳定 code（跨端契约），message 面向日志。"""

    code = "AI_ERROR"


class AiProviderNotConfigured(AiError):
    """未配置真实 Provider（生产环境 AI 功能的正确响应不是 500——用户指令 §九）。"""

    code = "AI_PROVIDER_NOT_CONFIGURED"


class AiTimeoutError(AiError):
    code = "AI_TIMEOUT"


class AiCircuitOpenError(AiError):
    """熔断打开：该 Provider 近期失败过多，快速失败给降级链。"""

    code = "AI_CIRCUIT_OPEN"


class AiSchemaInvalidError(AiError):
    """结构化输出重试耗尽仍不符合 Schema。"""

    code = "AI_SCHEMA_INVALID"


class AiRetriesExhaustedError(AiError):
    code = "AI_RETRIES_EXHAUSTED"


class AiUnknownPurposeError(AiError):
    code = "AI_PURPOSE_NOT_ALLOWED"
