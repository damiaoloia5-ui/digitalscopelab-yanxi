#!/usr/bin/env bash
# ============================================================
# 研析 YanXi · 本地启动 Spring Boot（source .env 注入连接信息）
# 用法：bash scripts/dev-api.sh
# ============================================================
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
if [ -f "$ROOT/.env" ]; then
  set -a
  # shellcheck disable=SC1091
  source "$ROOT/.env"
  set +a
else
  echo "未找到 .env（请先运行 bash scripts/doctor.sh）" >&2
  exit 1
fi

cd "$ROOT/services/api"
./mvnw -B -ntp spring-boot:run -pl yanxi-boot
