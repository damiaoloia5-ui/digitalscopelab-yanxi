# 恢复演练记录（Phase 15 起 · RUNBOOK §4）

| 日期 | 备份点 | sha256 校验 | 行数对账 | RTO | 执行人 | 备注 |
|---|---|---|---|---|---|---|
| （待首次执行：生产栈上线后季度演练；本地备份验证见 PROGRESS P15） | | | | | | |

## 本地备份管道验证（2026-09-28，开发环境）

- `scripts/backup.sh` 全流程通过：mysqldump 单事务 dump + MinIO 兜底 docker cp + sha256 MANIFEST + 保留策略 14 份。
- **恢复演练（本地）**：yanxi_restore 导入；行数对账一致（sys_user 67=67 / flyway history 24=24）；**RTO=2s**。
- healthcheck.sh 双路径验证：API down → ALERT（webhook 预留）；API up → OK(disk=39%)。
- 生产首次真实演练待用户部署生产栈后执行（届时填表）。
