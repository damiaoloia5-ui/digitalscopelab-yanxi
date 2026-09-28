#!/usr/bin/env bash
# 最小告警通道（Phase 15 · 48.P15：Prometheus/Grafana 属用户部署资源时的替代）
# cron：*/2 * * * * bash scripts/healthcheck.sh >> /var/log/yanxi-health.log 2>&1
set -uo pipefail
API="${YANXI_API_URL:-http://localhost:8080}"
DISK_THRESHOLD=85
WEBHOOK="${YANXI_ALERT_WEBHOOK:-}"   # 可选：企业微信/钉钉/Slack webhook

fail() {
  echo "[$(date '+%F %T')] ALERT: $1"
  if [ -n "$WEBHOOK" ]; then
    curl -s -X POST "$WEBHOOK" -H 'Content-Type: application/json' \
      -d "{\"text\":\"[YanXi] $1\"}" > /dev/null || true
  fi
  exit 1
}

curl -sf -m 5 "$API/healthz" > /dev/null || fail "API /healthz 不可达"
DISK=$(df -P . | awk 'NR==2 {gsub("%","",$5); print $5}')
[ "$DISK" -ge "$DISK_THRESHOLD" ] && fail "磁盘使用率 ${DISK}% ≥ ${DISK_THRESHOLD}%"
echo "[$(date '+%F %T')] OK (disk=${DISK}%)"
