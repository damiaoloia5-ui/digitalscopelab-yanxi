#!/usr/bin/env bash
# ============================================================
# Web 生产服务一键启动（RP：浏览器测试用；完全脱离调用会话）
# 产出：http://localhost:3200（生产模式 Next；API 反代到 :80）
# 前置：staging 栈已起（bash scripts/staging-up.sh）
# 用法：bash scripts/start-web-prod.sh [--rebuild]
#   --rebuild  代码有变更时重建（约 1 分钟）
# ============================================================
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WEB="$ROOT/apps/web"
cd "$WEB"

# 已在跑则先停（避免端口冲突）
powershell -Command "Get-CimInstance Win32_Process -Filter \"Name='node.exe'\" | Where-Object { \$_.CommandLine -like '*next*start*' -or \$_.CommandLine -like '*next*dev*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" 2>/dev/null || true
sleep 2

if [ "${1:-}" = "--rebuild" ] || [ ! -d ".next" ]; then
  echo "[build] 生产构建（rewrite 目标固化进构建——必须带 YANXI_API_ORIGIN）"
  YANXI_API_ORIGIN=http://localhost:80 npx next build
fi

echo "[start] :3200（独立进程，关掉本窗口也不影响）"
powershell -Command "\$env:YANXI_API_ORIGIN='http://localhost:80'; Start-Process -FilePath 'node' -ArgumentList 'node_modules/next/dist/bin/next','start','-p','3200' -WorkingDirectory '$(pwd -W 2>/dev/null || pwd)' -WindowStyle Hidden"
sleep 6
for i in $(seq 1 10); do
  curl -sf -m 4 http://localhost:3200/ > /dev/null 2>&1 && { echo "✅ http://localhost:3200 就绪"; exit 0; }
  sleep 3
done
echo "❌ 未就绪——检查：cd apps/web && YANXI_API_ORIGIN=http://localhost:80 npx next start -p 3200" >&2
exit 1
