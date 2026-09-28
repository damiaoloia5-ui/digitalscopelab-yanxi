#!/usr/bin/env bash
# ============================================================
# YanXi 备份体系（Phase 15 · 43 章）：
#   全量 mysqldump + MinIO 数据 cp + sha256 清单 + 保留 14 份
# 用法：bash scripts/backup.sh <备份根目录>（建议 cron 每日 02:00）
# 恢复：见 docs/ops/RUNBOOK.md「恢复演练」（RTO 计时从 truncate 开始）
# ============================================================
set -euo pipefail
ROOT="${1:-./backups}"
STAMP=$(date +%Y%m%d-%H%M%S)
DIR="${ROOT}/${STAMP}"
mkdir -p "${DIR}"

echo "[1/3] MySQL 全量 dump（yanxi 库，单事务一致性）"
docker exec yanxi-mysql mysqldump -uroot -p"${MYSQL_ROOT_PASSWORD:-dev-only-change-me}" \
  --single-transaction --routines --triggers --set-gtid-purged=OFF yanxi \
  | gzip > "${DIR}/mysql-yanxi.sql.gz"

echo "[2/3] MinIO 数据卷拷贝（mc mirror 兜底 docker cp）"
if docker exec yanxi-minio sh -c 'command -v tar' > /dev/null 2>&1; then
    docker exec yanxi-minio sh -c 'cd /data && tar cf - .' | gzip > "${DIR}/minio-data.tar.gz"
else
    docker cp yanxi-minio:/data "${DIR}/minio-data" && tar czf "${DIR}/minio-data.tar.gz" -C "${DIR}/minio-data" . && rm -rf "${DIR}/minio-data"
fi

echo "[3/3] sha256 清单"
( cd "${DIR}" && sha256sum *.gz > MANIFEST.sha256 )

# 保留策略：14 份（每日一份 ≈ 两周）
ls -1d "${ROOT}"/*/ | sort | head -n -14 | xargs -r rm -rf
echo "backup done: ${DIR}"
sha256sum "${DIR}/MANIFEST.sha256" || true
