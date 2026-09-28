# YanXi AI Worker 镜像（Staging/生产等价；AI Provider 默认关闭）
FROM python:3.12-slim
WORKDIR /srv
COPY services/ai-worker/pyproject.toml services/ai-worker/uv.lock ./
COPY services/ai-worker/app ./app
RUN pip install --no-cache-dir uv && uv sync --frozen --no-dev
EXPOSE 8100
CMD ["uv", "run", "--frozen", "uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8100"]
