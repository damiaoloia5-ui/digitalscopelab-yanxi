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


class MockProvider(AIProvider):
    """确定性 Mock：同请求同输出（可测可缓存）；结构化输出永远过 Schema。"""

    name = "mock"

    async def chat(self, request: ChatRequest) -> ChatResult:
        payload = json.dumps(
            {"purpose": request.purpose, "messages": [m.model_dump() for m in request.messages]},
            ensure_ascii=False,
            sort_keys=True,
        )
        digest = hashlib.sha256(payload.encode("utf-8")).hexdigest()[:12]
        structured = _schema_default(request.response_schema) if request.response_schema else None
        content = (
            json.dumps(structured, ensure_ascii=False)
            if structured is not None
            else json.dumps({"mock": True, "digest": digest}, ensure_ascii=False)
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
