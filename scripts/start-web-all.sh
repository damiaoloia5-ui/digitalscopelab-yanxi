#!/usr/bin/env bash
# ============================================================
# 研析 YanXi · 前台+后台一键启动脚本
#  - 前台 Web（Next.js）与 后台 Admin（Vite）同时拉起
#  - 端口被占自动 +1 寻找空闲端口（直到可用）
#  - 就绪后自动打开浏览器（前台 / 后台 / 接口健康）
#  - 脚本退出（Ctrl+C / 关窗）自动关闭所有拉起的进程并释放端口
#
# 用法：
#   bash scripts/start-web-all.sh              # 默认前台 3000、后台 5173 起找
#   WEB_PORT=3100 ADMIN_PORT=7100 bash scripts/start-web-all.sh
#   NO_OPEN=1 bash scripts/start-web-all.sh    # 只起服务不开浏览器（CI/调试）
# ============================================================
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

WEB_WANT="${WEB_PORT:-3000}"
ADMIN_WANT="${ADMIN_PORT:-5173}"
OPEN_BROWSER="${NO_OPEN:-0}"
LOG_DIR="$(mktemp -d)"
PIDS=()

# ---------- 工具 ----------

is_windows() { uname -s | grep -qE "MINGW|MSYS|CYGWIN"; }

port_busy() { netstat -ano 2>/dev/null | grep -E "[:.]$1[[:space:]]" | grep -qi LISTEN; }

# 从期望端口起逐个 +1，直到找到空闲端口（进度信息走 stderr，stdout 只回端口号）
find_free_port() {
  local p="$1"
  while port_busy "$p"; do
    echo "  · 端口 $p 已被占用，尝试 $((p+1)) …" >&2
    p=$((p + 1))
  done
  echo "$p"
}

wait_http_ok() { # $1=url $2=超时秒
  local url="$1" deadline=$((SECONDS + ${2:-90}))
  while [ $SECONDS -lt $deadline ]; do
    if curl -s -o /dev/null --max-time 3 "$url"; then return 0; fi
    sleep 1
  done
  return 1
}

kill_tree() { # $1=pid —— Windows 用 taskkill /T 连子进程一起收
  if is_windows; then taskkill //F //T //PID "$1" >/dev/null 2>&1; else kill -- -"$1" 2>/dev/null || kill "$1" 2>/dev/null; fi
}

kill_port() { # $1=port —— 兜底：直接杀占用该端口的监听进程
  #（Windows 下 pnpm→cmd→node 进程树常断链，按 PID 杀树会漏掉真正的 server）
  local pids
  pids=$(netstat -ano 2>/dev/null | grep -E "[:.]$1[[:space:]]" | grep -i LISTEN | awk '{print $NF}' | sort -u)
  for pid in $pids; do
    [ -n "$pid" ] && kill_tree "$pid"
  done
}

SHUTDOWN_FLAG="$LOG_DIR/.shutdown"
cleanup() {
  touch "$SHUTDOWN_FLAG" 2>/dev/null
  echo ""
  echo "[退出] 正在关闭本次拉起的服务并释放端口 …"
  for pid in "${PIDS[@]:-}"; do
    [ -n "$pid" ] && kill_tree "$pid"
  done
  # 兜底：按端口清残留监听（前台/后台/若启用则含 API 探测未占用端口无副作用）
  [ -n "${WEB_PORT_FREE:-}" ] && kill_port "$WEB_PORT_FREE"
  [ -n "${ADMIN_PORT_FREE:-}" ] && kill_port "$ADMIN_PORT_FREE"
  echo "[退出] 已全部关闭。"
}
trap cleanup EXIT
trap 'exit 130' INT TERM   # 经 exit 触发 EXIT 兜底，避免 cleanup 双跑

open_url() {
  if [ "$OPEN_BROWSER" = "1" ]; then return; fi
  if is_windows; then cmd //c start "" "$1" >/dev/null 2>&1; else xdg-open "$1" >/dev/null 2>&1 || open "$1" >/dev/null 2>&1; fi
}

# ---------- 0. API 后端探活（页面数据来源；不自动拉起 Docker 栈） ----------
# 探测必须校验响应体是研析 API（healthz 返回 {"status":"UP","service":"yanxi-api"}）：
# 只看"端口有 HTTP 响应"会把无关服务误当后端（实测：本机 8080 被 python range_server
# 占用，任何 HTTP 响应都算命中 → API 转发到它 → 页面全报错）。

is_yanxi_api() {
  local body
  body="$(curl -s --max-time 3 "$1/healthz" 2>/dev/null)"
  echo "$body" | grep -q '"service":"yanxi-api"'
}

API_ORIGIN=""
for cand in "http://localhost:80" "http://localhost:8080"; do
  if is_yanxi_api "$cand"; then
    API_ORIGIN="$cand"; break
  fi
done
if [ -n "$API_ORIGIN" ]; then
  echo "[API] 检测到后端：$API_ORIGIN"
else
  echo "[API] ⚠ 未检测到研析后端（:80/:8080 无 yanxi-api 响应）——页面能打开但登录/数据会报错。"
  echo "[API]   可先启动后端：docker compose -f infra/docker/docker-compose.staging.yml --env-file infra/docker/staging.env up -d"
  echo "[API]   （重开本脚本即可自动接上；已开的页面需刷新）"
  API_ORIGIN="http://localhost:80"
fi

# ---------- 0.5 清理本项目残留 dev 实例 ----------
# Next.js dev 有单实例锁（.next/dev）：旧实例还在跑时新实例直接拒绝启动退出
#（实测：上次双击的服务没关干净 → 本次换端口起 → "Another next dev server is
# already running" → 进程秒退 → 脚本报异常）。双击语义 = 全新启动，先清残留。

cleanup_stale_dev() {
  local pids
  if is_windows; then
    pids=$(powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { \$_.CommandLine -match '研析考研真题训练平台' -and \$_.CommandLine -match 'next|vite' -and \$_.Name -eq 'node.exe' } | Select-Object -ExpandProperty ProcessId" 2>/dev/null | tr -d '\r')
  else
    pids=$(pgrep -f "研析考研真题训练平台.*(next dev|vite)" 2>/dev/null)
  fi
  for pid in $pids; do
    [ -n "$pid" ] && kill_tree "$pid" && echo "[清理] 已结束残留 dev 进程 $pid"
  done
  # 旧脚本实例竞态防护：上一实例退出时的清理会按端口杀掉本实例刚起的服务
  #（实测竞态：新实例 Ready 后被旧实例的 EXIT trap 误杀）。连旧脚本一起清。
  local old_scripts
  old_scripts=$(ps -ef 2>/dev/null | grep "[s]tart-web-all" | awk '{print $2}')
  for pid in $old_scripts; do
    [ -n "$pid" ] && [ "$pid" != "$$" ] && kill "$pid" 2>/dev/null && echo "[清理] 已结束旧脚本实例 $pid"
  done
}
cleanup_stale_dev

# ---------- 1. 找端口 ----------

echo "[端口] 前台从 $WEB_WANT、后台从 $ADMIN_WANT 开始探测空闲端口 …"
WEB_PORT_FREE="$(find_free_port "$WEB_WANT")"
ADMIN_PORT_FREE="$(find_free_port "$ADMIN_WANT")"
echo "[端口] 前台 Web  → $WEB_PORT_FREE"
echo "[端口] 后台 Admin → $ADMIN_PORT_FREE"

# ---------- 2. 启动（子进程，日志落临时目录） ----------

echo "[启动] 前台 Web（Next.js dev）…  日志：$LOG_DIR/web.log"
YANXI_API_ORIGIN="$API_ORIGIN" pnpm --filter @yanxi/web dev -p "$WEB_PORT_FREE" > "$LOG_DIR/web.log" 2>&1 &
PIDS+=($!)

echo "[启动] 后台 Admin（Vite dev）…  日志：$LOG_DIR/admin.log"
pnpm --filter @yanxi/admin dev --port "$ADMIN_PORT_FREE" --strictPort > "$LOG_DIR/admin.log" 2>&1 &
PIDS+=($!)

# 任一服务进程意外退出则整体退出（主动清理时经关闭标志文件静默收场，不误报）
monitor() {
  while :; do
    if [ -f "$SHUTDOWN_FLAG" ]; then exit 0; fi
    for pid in "${PIDS[@]:-}"; do
      if [ -n "$pid" ] && ! kill -0 "$pid" 2>/dev/null; then
        if [ -f "$SHUTDOWN_FLAG" ]; then exit 0; fi
        echo "[异常] 进程 $pid 已退出，查看日志：$LOG_DIR/"
        exit 1
      fi
    done
    sleep 2
  done
}
monitor &
MONITOR_PID=$!
PIDS+=("$MONITOR_PID")

# ---------- 3. 等就绪并开浏览器 ----------

echo "[等待] 服务就绪（最长 120s）…"
WEB_OK=0; ADMIN_OK=0
deadline=$((SECONDS + 120))
while [ $SECONDS -lt $deadline ]; do
  [ "$WEB_OK" = 0 ]   && wait_http_ok "http://localhost:$WEB_PORT_FREE/" 3   && WEB_OK=1
  [ "$ADMIN_OK" = 0 ] && wait_http_ok "http://localhost:$ADMIN_PORT_FREE/" 3 && ADMIN_OK=1
  [ "$WEB_OK" = 1 ] && [ "$ADMIN_OK" = 1 ] && break
  sleep 1
done

echo ""
if [ "$WEB_OK" = 1 ]; then
  echo "[就绪] 前台 Web  → http://localhost:$WEB_PORT_FREE"
  open_url "http://localhost:$WEB_PORT_FREE/"
else
  echo "[失败] 前台 Web 未就绪，日志尾部："; tail -n 15 "$LOG_DIR/web.log"
fi
if [ "$ADMIN_OK" = 1 ]; then
  echo "[就绪] 后台 Admin → http://localhost:$ADMIN_PORT_FREE"
  open_url "http://localhost:$ADMIN_PORT_FREE/"
else
  echo "[失败] 后台 Admin 未就绪，日志尾部："; tail -n 15 "$LOG_DIR/admin.log"
fi
if [ "$WEB_OK" = 1 ] && [ "$ADMIN_OK" = 1 ]; then
  echo ""
  echo "============================================================"
  echo " 全部就绪。按 Ctrl+C 退出将自动关闭服务并释放端口。"
  echo " 日志目录：$LOG_DIR"
  echo "============================================================"
else
  exit 1
fi

# ---------- 4. 前台挂起（等 Ctrl+C） ----------

wait
