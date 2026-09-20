"""健康检查测试。"""

from __future__ import annotations

from fastapi.testclient import TestClient

from app.main import app


def test_healthz_returns_up() -> None:
    with TestClient(app) as client:
        resp = client.get("/healthz")
        assert resp.status_code == 200
        body = resp.json()
        assert body["status"] == "UP"
        assert body["service"] == "yanxi-ai-worker"
