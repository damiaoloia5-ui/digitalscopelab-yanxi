# YanXi AI Worker 镜像（Staging/生产等价；AI Provider 默认关闭）
#
# 构建口味（pyproject 声明 paddlepaddle CPU 基线 + gpu 可选组，二者互斥）：
#   cpu（默认）——生产服务器（无 GPU）直接构建即可；
#   gpu——本机 GPU 采集/开发：docker build --build-arg YANXI_WORKER_FLAVOR=gpu ...
# 构建上下文 = 仓库 services/ 目录（与 staging-up.sh 一致）：
#   docker build -t yanxi/ai-worker:latest -f infra/docker/worker.Dockerfile services
FROM python:3.12-slim
ARG YANXI_WORKER_FLAVOR=cpu
ENV YANXI_WORKER_FLAVOR=${YANXI_WORKER_FLAVOR}
WORKDIR /srv
# libgomp1：CPU 版 paddlepaddle/onnxruntime 的 OpenMP 运行时（slim 基镜像缺失）
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 \
    && rm -rf /var/lib/apt/lists/*
COPY ai-worker/pyproject.toml ai-worker/uv.lock ./
COPY ai-worker/app ./app
RUN pip install --no-cache-dir uv \
    && if [ "$YANXI_WORKER_FLAVOR" = "gpu" ]; then uv sync --frozen --no-dev --extra gpu; else uv sync --frozen --no-dev --extra cpu; fi
EXPOSE 8100
CMD ["sh", "-c", "if [ \"$YANXI_WORKER_FLAVOR\" = \"gpu\" ]; then exec uv run --frozen --no-dev --extra gpu uvicorn app.main:app --host 0.0.0.0 --port 8100; else exec uv run --frozen --no-dev --extra cpu uvicorn app.main:app --host 0.0.0.0 --port 8100; fi"]
