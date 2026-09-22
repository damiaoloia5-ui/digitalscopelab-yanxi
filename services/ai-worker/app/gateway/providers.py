"""Provider 适配器（计划书 23.4：注册制，切换模型=改配置）。

- MockProvider：确定性输出 + Schema 遵从，零外呼（开发/测试/D1 决策前默认）。
- OpenAICompatProvider：OpenAI 兼容协议（/chat/completions + /embeddings）——
  协议本身无厂商绑定（智谱/通义/DeepSeek/自托管 vLLM 均兼容）；
  endpoint/key 仅从环境变量读取，未配置时不可用（不内置任何密钥）。
  endpoint 校验：仅 https；私网/环回目标需显式 YANXI_LLM_ALLOW_PRIVATE=1（自托管场景）。
"""

from __future__ import annotations

import hashlib
import ipaddress
import json
import os
import socket
import urllib.parse
import urllib.request

from .base import AIProvider, ChatRequest, ChatResult, EmbedRequest, EmbedResult, Usage


def _validate_endpoint(endpoint: str) -> None:
    """SSRF 边界：仅 https；解析目标 IP，私网/环回/链路本地需显式开关。"""
    parsed = urllib.parse.urlparse(endpoint)
    if parsed.scheme != "https":
        raise RuntimeError("LLM endpoint 必须为 https（生产厂商 API）")
    host = parsed.hostname or ""
    allow_private = os.environ.get("YANXI_LLM_ALLOW_PRIVATE", "") == "1"
    if allow_private:
        return
    try:
        infos = socket.getaddrinfo(host, None)
    except OSError as exc:
        raise RuntimeError(f"LLM endpoint 主机无法解析：{host}") from exc
    for info in infos:
        ip = ipaddress.ip_address(info[4][0])
        if ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved:
            raise RuntimeError(
                "LLM endpoint 解析到私网/环回地址；自托管场景需显式设置 YANXI_LLM_ALLOW_PRIVATE=1"
            )


def _schema_default(schema: dict | None) -> object:
    """按 JSON Schema 生成最小合法实例（Mock 遵从结构化输出契约）。"""
    if not isinstance(schema, dict):
        return "mock"
    if "enum" in schema and schema["enum"]:
        return schema["enum"][0]
    t = schema.get("type")
    if t == "object" or "properties" in schema:
        out: dict = {}
        for k, v in (schema.get("properties") or {}).items():
            if k in (schema.get("required") or []):
                out[k] = _schema_default(v)
        return out
    if t == "array":
        item = schema.get("items")
        # 至少给一个元素让数组语义可用（label/score 类结构）
        return [_schema_default(item)] if item else []
    if t == "string":
        return "mock"
    if t == "integer":
        return 0
    if t == "number":
        return 0.5
    if t == "boolean":
        return True
    return None


MOCK_PAYLOADS: dict[str, dict] = {
    # 各用途的固定中文内容（§八：Mock 返回固定但符合 Schema 的结果；明示 MOCK 前缀）
    "LEARN_EXPLAIN": {
        "explanation": (
            "【MOCK】本题考查对应知识点的定义与基本应用。解题关键在于识别题目条件"
            "与所求之间的联系，套用标准方法即可。配置真实 AI Provider 后，"
            "此处将生成基于本题上下文的个性化讲解。"
        ),
        "keySteps": [
            "【MOCK】第一步：审题，标记已知条件",
            "【MOCK】第二步：选择对应定理/公式",
            "【MOCK】第三步：代入计算并核对量纲",
        ],
        "relatedKp": "MOCK-KP",
    },
    "ANNOTATE_KP": {
        "kpNames": ["MOCK-KP-A", "MOCK-知识点A"],
        "confidence": 0.5,
        "reason": "【MOCK】规则标注建议，等待人工确认（AI 结果只能是 Candidate）",
    },
    "ANNOTATE_PATTERN": {
        "patternNames": ["MOCK-考法A"],
        "confidence": 0.5,
        "reason": "【MOCK】候选考法，等待人工确认",
    },
    "WRONG_REASON_SUGGEST": {
        "errorTypes": ["概念错误"],
        "reason": "【MOCK】基于错误模式的建议标签，可在错题本中修改",
    },
    "EXPLANATION_DRAFT": {
        "draft": (
            "【MOCK】解析草稿：本题的考点与标准解法概述"
            "（人工审核后才会进入题目——AI 草稿永不覆盖人工解析）。"
        ),
    },
    "VARIANT_GENERATE": {
        "stem": "【MOCK】变式题干：与母题同考点、更换数值与情境的练习题。",
        "answer": {"type": "choice", "correctKeys": ["A"]},
        "options": [
            {"key": "A", "text": "【MOCK】选项 A"},
            {"key": "B", "text": "【MOCK】选项 B"},
            {"key": "C", "text": "【MOCK】选项 C"},
            {"key": "D", "text": "【MOCK】选项 D"},
        ],
        "originNote": "AI_VARIANT — 由 Mock 生成，不得伪装为真实题目",
    },
    "SUBJECTIVE_GRADE": {
        # 22.4 结构：低置信（0.5 < 0.85 阈值）→ 系统进人工复核（Mock 行为即低置信路径）
        "items": [],
        "total_awarded": 0,
        "error_analysis": {"error_types": [], "detail": "【MOCK】低置信输出，进入人工复核"},
        "kp_feedback": [],
        "confidence": 0.5,
        "needs_human_review": True,
    },
    "FILL_BLANK_JUDGE": {"verdict": "WRONG", "confidence": 0.5, "note": "【MOCK】"},
    "EMBED_QUESTION": {},
}


def _merge_mock(purpose: str, schema: dict | None) -> object:
    """purpose 固定内容 + Schema 遵从裁剪（类型不符的键丢弃，缺失必填用默认）。"""
    base = dict(MOCK_PAYLOADS.get(purpose, {}))
    if not isinstance(schema, dict):
        return base or {"mock": True}
    props = schema.get("properties") or {}
    required = set(schema.get("required") or [])
    out: dict = {}
    for key, sub in props.items():
        expected = sub.get("type") if isinstance(sub, dict) else None
        if key in base:
            value = base[key]
            ok = {
                "string": isinstance(value, str),
                "integer": isinstance(value, int) and not isinstance(value, bool),
                "number": isinstance(value, (int, float)) and not isinstance(value, bool),
                "boolean": isinstance(value, bool),
                "array": isinstance(value, list),
                "object": isinstance(value, dict),
            }.get(expected, True)
            if ok:
                out[key] = value
                continue
        if key in required:
            out[key] = _schema_default(sub)
    return out


class MockProvider(AIProvider):
    """确定性 Mock：同请求同输出（可测可缓存）；固定中文内容 + Schema 遵从；零外呼。"""

    name = "mock"

    async def chat(self, request: ChatRequest) -> ChatResult:
        payload = json.dumps(
            {"purpose": request.purpose, "messages": [m.model_dump() for m in request.messages]},
            ensure_ascii=False,
            sort_keys=True,
        )
        digest = hashlib.sha256(payload.encode("utf-8")).hexdigest()[:12]
        if request.response_schema is not None:
            structured = _merge_mock(request.purpose, request.response_schema)
            content = json.dumps(structured, ensure_ascii=False)
        else:
            structured = None
            content = json.dumps(
                MOCK_PAYLOADS.get(request.purpose, {}).get(
                    "explanation", json.dumps({"mock": True, "digest": digest}, ensure_ascii=False)
                ),
                ensure_ascii=False,
            )
        return ChatResult(
            content=content,
            structured=structured,
            provider=self.name,
            model=f"mock-{request.purpose.lower()}",
            usage=Usage(input_tokens=len(payload) // 4, output_tokens=len(content) // 4),
        )

    async def embed(self, request: EmbedRequest) -> EmbedResult:
        vectors = []
        for text in request.texts:
            h = hashlib.sha256(text.encode("utf-8")).digest()
            vectors.append([(b / 255.0) * 2 - 1 for b in h[:16]])
        return EmbedResult(vectors=vectors, provider=self.name, model="mock-embed", dim=16)


class OpenAICompatProvider(AIProvider):
    """OpenAI 兼容协议适配器（D1 决策后启用；密钥仅环境变量）。"""

    name = "openai-compat"

    def __init__(self, endpoint: str | None = None, api_key: str | None = None) -> None:
        self.endpoint = endpoint or os.environ.get("YANXI_LLM_ENDPOINT", "")
        self.api_key = api_key or os.environ.get("YANXI_LLM_API_KEY", "")

    @property
    def configured(self) -> bool:
        return bool(self.endpoint and self.api_key)

    def _post(self, path: str, payload: dict) -> dict:
        if not self.configured:
            raise RuntimeError(
                "OpenAI 兼容提供方未配置（YANXI_LLM_ENDPOINT/YANXI_LLM_API_KEY）——D1 决策后注入"
            )
        _validate_endpoint(self.endpoint)
        req = urllib.request.Request(
            self.endpoint.rstrip("/") + path,
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json", "Authorization": f"Bearer {self.api_key}"},
            method="POST",
        )
        with urllib.request.urlopen(req, timeout=60) as resp:
            return json.loads(resp.read().decode("utf-8"))

    async def chat(self, request: ChatRequest, model: str = "todo-route-model") -> ChatResult:
        body: dict = {
            "model": model,
            "messages": [m.model_dump() for m in request.messages],
        }
        if request.response_schema is not None:
            body["response_format"] = {"type": "json_object"}
        if request.temperature is not None:
            body["temperature"] = request.temperature
        if request.max_output_tokens is not None:
            body["max_tokens"] = request.max_output_tokens
        data = self._post("/chat/completions", body)
        choice = data["choices"][0]["message"]
        content = choice.get("content") or ""
        structured = json.loads(content) if request.response_schema is not None else None
        usage = data.get("usage") or {}
        return ChatResult(
            content=content,
            structured=structured,
            provider=self.name,
            model=data.get("model", model),
            usage=Usage(
                input_tokens=int(usage.get("prompt_tokens", 0)),
                output_tokens=int(usage.get("completion_tokens", 0)),
            ),
        )

    async def embed(self, request: EmbedRequest, model: str = "todo-route-model") -> EmbedResult:
        data = self._post("/embeddings", {"model": model, "input": request.texts})
        vectors = [item["embedding"] for item in data["data"]]
        return EmbedResult(
            vectors=vectors,
            provider=self.name,
            model=data.get("model", model),
            dim=len(vectors[0]) if vectors else 0,
        )


_REGISTRY: dict[str, AIProvider] = {}


def register(provider: AIProvider) -> None:
    _REGISTRY[provider.name] = provider


def resolve(name: str) -> AIProvider:
    if name not in _REGISTRY:
        if name == "mock":
            register(MockProvider())
        elif name == "openai-compat":
            register(OpenAICompatProvider())
        else:
            raise KeyError(f"未注册的 AI 提供方：{name}")
    return _REGISTRY[name]
