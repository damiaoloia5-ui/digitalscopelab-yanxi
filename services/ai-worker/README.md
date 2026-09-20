# YanXi AI Worker

Python 3.12 + FastAPI（uv 管理）。Phase 0 仅含健康检查与 AI Model Gateway 接口骨架；
实现自 Phase 8（计划书 23/33 章）。

```bash
# 安装（精确版本锁定于 uv.lock）
uv sync --frozen

# 检查
uv run --frozen ruff check .
uv run --frozen pytest

# 本地启动
uv run uvicorn app.main:app --reload --port 8100
```

红线：模型厂商密钥仅从环境变量注入；本服务不面向公网。
