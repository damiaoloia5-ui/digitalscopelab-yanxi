#!/usr/bin/env bash
# ============================================================
# 研析 YanXi · 一键全量检查（与 CI 等价的本地入口）
#  1) pnpm install（frozen，依赖锁定校验）
#  2) 前端：lint / typecheck / test / build
#  3) OpenAPI 契约静态校验
#  4) Java：mvn verify（含 Spotless/Checkstyle/ArchUnit/
#     Testcontainers 集成测试/契约子集校验）
#  5) Python：ruff / pytest
# 用法：bash scripts/check-all.sh
# ============================================================
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

echo "========== [1/5] pnpm install --frozen-lockfile =========="
pnpm install --frozen-lockfile

echo "========== [2/5] 前端 lint / typecheck / test / build =========="
pnpm lint
pnpm typecheck
pnpm test
pnpm build

echo "========== [3/5] OpenAPI 契约静态校验 =========="
# 本机 GPU 口味（CPU 基线 + gpu 可选组互斥；CI 走默认 CPU，见 ci.yml）
(cd services/ai-worker && uv run --frozen --extra gpu python ../../scripts/validate-openapi.py)

echo "========== [4/5] Java mvn verify =========="
(cd services/api && ./mvnw -B -ntp verify)

echo "========== [5/5] Python ruff / pytest =========="
(cd services/ai-worker && uv run --frozen --extra gpu ruff check . && uv run --frozen --extra gpu pytest)

echo "=========================================="
echo "ALL GREEN：全量检查通过。"
