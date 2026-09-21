"""Worker 配置（环境变量注入；红线：不写任何默认口令）。"""

from __future__ import annotations

import os


def _env(key: str, default: str = "") -> str:
    return os.environ.get(key, default)


MYSQL_HOST = _env("YANXI_MYSQL_HOST", "localhost")
MYSQL_PORT = int(_env("YANXI_MYSQL_PORT", "13306"))
MYSQL_USER = _env("YANXI_MYSQL_USER", "root")
MYSQL_PASSWORD = _env("YANXI_MYSQL_PASSWORD")
MYSQL_DB = _env("YANXI_MYSQL_DB", "yanxi")

REDIS_HOST = _env("REDIS_HOST", "localhost")
REDIS_PORT = int(_env("REDIS_PORT", "6379"))
TASK_STREAM = "ai:tasks"
CONSUMER_GROUP = "ai-worker"
CONSUMER_NAME = _env("YANXI_WORKER_NAME", "worker-1")

MINIO_ENDPOINT = _env("YANXI_MINIO_ENDPOINT", "localhost:9000")
MINIO_ACCESS_KEY = _env("YANXI_MINIO_ACCESS_KEY")
MINIO_SECRET_KEY = _env("YANXI_MINIO_SECRET_KEY")
MINIO_BUCKET = _env("YANXI_MINIO_BUCKET", "yanxi")

# 识别设备：gpu 需 CUDA 运行库（本机经 torch/lib DLL 注入，见 D2 TD-009）
DEVICE = _env("YANXI_OCR_DEVICE", "cpu")
# Paddle GPU 轮子所在索引安装位（engines.py 探测 torch/lib 用）
ENABLE_PADDLE = _env("YANXI_ENABLE_PADDLE", "1") == "1"
ENABLE_FORMULA = _env("YANXI_ENABLE_FORMULA", "1") == "1"
# KaTeX 校验（node + katex；渲染通过≠公式正确，仅语法合法性）
KATEX_NODE_SCRIPT = os.path.join(os.path.dirname(__file__), "katex", "check.mjs")
