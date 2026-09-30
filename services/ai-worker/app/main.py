"""FastAPI 入口（Phase 0 健康检查 + P8 AI 端点：status/task/embed）。

启动（开发）：
    uv run uvicorn app.main:app --reload --port 8100

P8 语义（用户指令）：
- /ai/status：Provider 配置状态 + Feature Flags 快照（Java ai-bridge 代理给前端）；
- /ai/task：业务统一入口 {purpose, variables} → PromptRegistry 渲染 → Gateway；
  生产环境未配置真实 Provider → 409 AI_PROVIDER_NOT_CONFIGURED（不 500）；
  开发环境（YANXI_AI_ALLOW_MOCK=1，默认开）→ Mock 固定内容；
- /ai/embed：向量接口（Mock 默认；真实 Embedding 属 D1-LIVE 后）。
"""

from __future__ import annotations

import os

from fastapi import FastAPI, File, HTTPException, UploadFile
from pydantic import BaseModel, Field

from app import APP_DESCRIPTION
from app.acquisition import build_query, extract_pdf, fetch_pdf, search_pdf
from app.acquisition.fetch import FetchError
from app.flags import real_provider_configured, snapshot
from app.gateway import DefaultAIModelGateway, errors
from app.gateway.base import ChatMessage, ChatRequest, EmbedRequest
from app.gateway.gateway import BudgetExceeded
from app.prompts import UnknownPurposeError, output_schema_for, prompt_for, render


class TaskRequest(BaseModel):
    """业务统一任务请求（模块级：FastAPI 才能识别为 body 参数）。"""

    purpose: str
    variables: dict[str, object] = Field(default_factory=dict)


class AcquisitionSearchRequest(BaseModel):
    """自动采集：搜索候选（exam=方案 key，year=年份）。"""

    exam: str
    year: int
    extra: str | None = None


class AcquisitionExtractRequest(BaseModel):
    """自动采集：下载 + 提取（url 指向公网 PDF）。"""

    url: str


def create_app() -> FastAPI:
    """应用工厂（便于测试与多实例部署）。"""
    app = FastAPI(
        title="YanXi AI Worker",
        version="0.1.0",
        description=APP_DESCRIPTION,
    )
    gateway = DefaultAIModelGateway()

    allow_mock = os.environ.get("YANXI_AI_ALLOW_MOCK", "1") == "1"

    @app.get("/healthz")
    def healthz() -> dict[str, str]:
        return {"status": "UP", "service": "yanxi-ai-worker"}

    @app.get("/ai/status")
    def ai_status() -> dict[str, object]:
        return {
            "realProviderConfigured": real_provider_configured(),
            "mockAllowed": allow_mock,
            "flags": snapshot(),
        }

    @app.post("/ai/task")
    async def ai_task(req: TaskRequest) -> dict[str, object]:
        # §九：生产未配置真实 Provider → 结构化「未配置」而非系统错误
        if not real_provider_configured() and not allow_mock:
            raise HTTPException(
                status_code=409,
                detail={
                    "code": "AI_PROVIDER_NOT_CONFIGURED",
                    "message": "AI 功能暂未配置（Provider 未启用）",
                },
            )
        try:
            spec = prompt_for(req.purpose)
        except UnknownPurposeError:
            raise HTTPException(
                status_code=400,
                detail={"code": "AI_PURPOSE_NOT_ALLOWED", "message": "未知 AI 用途"},
            ) from None
        try:
            prompt_text = render(spec["template"], req.variables)
        except KeyError as exc:
            raise HTTPException(
                status_code=400,
                detail={"code": "AI_PROMPT_VARIABLE_MISSING", "message": str(exc)},
            ) from None
        request = ChatRequest(
            purpose=req.purpose,
            messages=[ChatMessage(role="user", content=prompt_text)],
            response_schema=output_schema_for(req.purpose),
        )
        try:
            result = await gateway.chat(request)
        except BudgetExceeded:
            raise HTTPException(
                status_code=429, detail={"code": "AI_BUDGET_EXCEEDED", "message": "AI 预算已用尽"}
            ) from None
        except errors.AiError as exc:
            detail = {"code": exc.code, "message": str(exc)}
            raise HTTPException(status_code=502, detail=detail) from None
        return {
            "content": result.content,
            "structured": result.structured,
            "provider": result.provider,
            "model": result.model,
            "mock": result.provider == "mock",
            "promptVersion": spec["version"],
        }

    @app.post("/ai/embed")
    async def ai_embed(req: EmbedRequest) -> dict[str, object]:
        if not real_provider_configured() and not allow_mock:
            raise HTTPException(
                status_code=409,
                detail={"code": "AI_PROVIDER_NOT_CONFIGURED", "message": "向量能力暂未配置"},
            )
        result = await gateway.embed(req)
        return {
            "vectors": result.vectors,
            "dim": result.dim,
            "provider": result.provider,
            "model": result.model,
            "mock": result.provider == "mock",
        }

    # ---- 自动采集（内容导入指南 通道零；Java ai-bridge 以 REVIEWER 门禁代理）----

    @app.post("/acquisition/search")
    def acquisition_search(req: AcquisitionSearchRequest) -> dict[str, object]:
        query = build_query(req.exam, req.year, req.extra)
        try:
            candidates = search_pdf(query)
        except FetchError as e:
            raise HTTPException(
                status_code=502, detail={"code": "ACQUISITION_SEARCH_FAILED", "message": str(e)}
            ) from None
        return {"query": query, "candidates": candidates}

    @app.post("/acquisition/extract")
    def acquisition_extract(req: AcquisitionExtractRequest) -> dict[str, object]:
        try:
            pdf_bytes = fetch_pdf(req.url)
        except FetchError as e:
            raise HTTPException(
                status_code=400, detail={"code": "ACQUISITION_FETCH_FAILED", "message": str(e)}
            ) from None
        try:
            package = extract_pdf(pdf_bytes, upload=True)
        except Exception as e:  # noqa: BLE001
            raise HTTPException(
                status_code=422,
                detail={"code": "ACQUISITION_EXTRACT_FAILED", "message": f"提取失败：{e}"},
            ) from None
        package["sourceUrl"] = req.url
        return package

    @app.post("/acquisition/extract-file")
    async def acquisition_extract_file(file: UploadFile = File(...)) -> dict[str, object]:
        """人工上传通道：PDF 字节直提（Java 侧已完成落库+溯源，这里只负责解析打包）。"""
        pdf_bytes = await file.read()
        if len(pdf_bytes) > 50 * 1024 * 1024:
            raise HTTPException(
                status_code=413,
                detail={
                    "code": "ACQUISITION_FILE_TOO_LARGE", "message": "PDF 超过 50MB 上限"
                },
            )
        if not pdf_bytes.startswith(b"%PDF"):
            raise HTTPException(
                status_code=400,
                detail={
                    "code": "ACQUISITION_NOT_PDF", "message": "仅支持 PDF 文件（魔数校验失败）"
                },
            )
        try:
            package = extract_pdf(pdf_bytes, upload=True)
        except Exception as e:  # noqa: BLE001
            raise HTTPException(
                status_code=422,
                detail={"code": "ACQUISITION_EXTRACT_FAILED", "message": f"提取失败：{e}"},
            ) from None
        package["sourceUrl"] = None
        package["filename"] = file.filename
        return package

    return app


app = create_app()
