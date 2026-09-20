#!/usr/bin/env bash
# ============================================================
# 研析 YanXi · 开发环境预检（计划书 Phase 0 风险项：Windows 工具链兼容）
# 用法：bash scripts/doctor.sh
# 退出码：0=关键项全部就绪；1=存在关键缺失
# ============================================================
set -uo pipefail

GREEN=$'\033[32m'; RED=$'\033[31m'; YELLOW=$'\033[33m'; NC=$'\033[0m'
fail=0

ok()   { echo "  ${GREEN}[PASS]${NC} $*"; }
bad()  { echo "  ${RED}[FAIL]${NC} $*"; fail=1; }
warn() { echo "  ${YELLOW}[WARN]${NC} $*"; }

check() { # check <命令> <说明> [关键(1)/可选(0)]
  local cmd="$1" desc="$2" critical="${3:-1}"
  if command -v "$cmd" >/dev/null 2>&1; then
    local v; v=$("$cmd" --version 2>&1 | head -1)
    ok "$desc：$v"
  else
    if [ "$critical" = "1" ]; then bad "$desc：未安装（命令 $cmd）"; else warn "$desc：未安装（命令 $cmd，可选）"; fi
  fi
}

echo "== 研析 YanXi 开发环境预检 =="

check git    "Git"          1
check node   "Node.js(>=24)" 1
check pnpm   "pnpm(>=11)"   1
check uv     "uv(Python)"   1
check docker "Docker"       1

# Java 关键版本 >= 21
if command -v java >/dev/null 2>&1; then
  jmajor=$(java -version 2>&1 | head -1 | sed -E 's/.*version "([0-9]+).*/\1/')
  if [ "${jmajor:-0}" -ge 21 ] 2>/dev/null; then
    ok "Java(>=21)：$(java -version 2>&1 | head -1)"
  else
    bad "Java 版本过低（当前主版本 ${jmajor:-?}，需 >=21）"
  fi
else
  bad "Java：未安装"
fi

# Docker Compose 与守护进程
if command -v docker >/dev/null 2>&1; then
  if docker compose version >/dev/null 2>&1; then
    ok "Docker Compose：$(docker compose version 2>&1 | head -1)"
  else
    bad "Docker Compose 插件不可用"
  fi
  if docker info >/dev/null 2>&1; then
    ok "Docker 守护进程：运行中"
  else
    warn "Docker 守护进程未运行（Testcontainers 集成测试将跳过，CI 会强制执行）"
  fi
fi

# Maven：可选（本仓库自带 mvnw 包装器，可自动下载）
check mvn "Maven（可选，仓库含 mvnw 自举）" 0

# Python：可选（uv 可自行托管 3.12）
check python "系统 Python（可选，uv 可托管 3.12）" 0

# .env 引导
root="$(cd "$(dirname "$0")/.." && pwd)"
if [ ! -f "$root/.env" ]; then
  if [ -f "$root/.env.example" ]; then
    cp "$root/.env.example" "$root/.env"
    warn "未发现 .env，已从 .env.example 复制占位版：$root/.env（dev 环境可直接用，生产凭据走密钥服务）"
  else
    warn "未找到 .env.example"
  fi
else
  ok ".env 已存在"
fi

echo "------------------------------------------"
if [ "$fail" = "0" ]; then
  echo "${GREEN}预检通过。${NC}后续：pnpm dev:up 启动基础设施；bash scripts/check-all.sh 全量检查。"
else
  echo "${RED}存在关键缺失，请先补齐上述 FAIL 项。${NC}"
fi
exit "$fail"
