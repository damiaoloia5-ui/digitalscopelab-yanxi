"""FastAPI 入口（Phase 0：健康检查 + 应用工厂）。

启动（开发）：
    uv run uvicorn app.main:app --reload --port 8100
"""

from __future__ import annotations

from fastapi import FastAPI

from app import APP_DESCRIPTION


def create_app() -> FastAPI:
    """应用工厂（便于测试与多实例部署）。"""
    app = FastAPI(
        title="YanXi AI Worker",
        version="0.1.0",
        description=APP_DESCRIPTION,
    )

    @app.get("/healthz")
    def healthz() -> dict[str, str]:
        return {"status": "UP", "service": "yanxi-ai-worker"}

    return app


app = create_app()
