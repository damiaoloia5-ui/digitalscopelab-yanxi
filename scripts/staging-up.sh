#!/usr/bin/env bash
# ============================================================
# YanXi Staging 起栈（RP-5 · 总指令 §十三/十四）
# 生产等价配置在**本机**起栈（不购买任何资源；AI Provider 默认关闭）：
#   Nginx + Java API + Python Worker + Web + MySQL + Redis + MinIO
# 端口：80（Nginx 入口，避开本机 8080/3000/13306）
# 镜像：本地构建（yanxi/api、yanxi/web、yanxi/ai-worker）
# 用法：bash scripts/staging-up.sh [--build] ；--build 首次/代码变更后传
# ============================================================
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

ENV_FILE="infra/docker/staging.env"
if [ ! -f "$ENV_FILE" ]; then
  echo "缺少 $ENV_FILE（从 .env 复制并按需修改——不写入真实凭据）" >&2
  exit 1
fi

if [ "${1:-}" = "--build" ]; then
  echo "[build] API fat jar（注入版本信息）"
  COMMIT=$(git rev-parse --short HEAD 2>/dev/null || echo unknown)
  BTIME=$(date -u +%Y-%m-%dT%H:%M:%SZ)
  (cd services/api && ./mvnw -B -ntp -DskipTests clean package -pl yanxi-boot -am -Dspring-boot.repackage.skip=false \
    -Dyanxi.build.commit="${COMMIT}" -Dyanxi.build.time="${BTIME}" -Dyanxi.build.env=staging \
    && cp yanxi-boot/target/yanxi-boot-0.1.0-SNAPSHOT.jar ../docker/api.jar)
  echo "[build] api image"
  docker build -t yanxi/api:latest -f infra/docker/api.Dockerfile services/docker
  echo "[build] worker image"
  docker build -t yanxi/ai-worker:latest -f infra/docker/worker.Dockerfile services
  echo "[build] web image（Next standalone）"
  (cd apps/web && pnpm build && docker build -t yanxi/web:latest -f ../../infra/docker/web.Dockerfile .)
fi

echo "[up] staging stack"
docker compose --env-file "$ENV_FILE" -f infra/docker/docker-compose.staging.yml up -d
echo "[wait] health"
for i in $(seq 1 30); do
  sleep 4
  if curl -sf http://localhost:80/healthz > /dev/null 2>&1; then
    echo "staging healthy: http://localhost:80（Web）/ http://localhost:80/healthz"
    exit 0
  fi
done
echo "staging 未在 120s 内就绪——查看：docker compose -f infra/docker/docker-compose.staging.yml logs" >&2
exit 1
