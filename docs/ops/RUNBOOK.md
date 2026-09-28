# 应急手册 / Runbook（Phase 15 · 48.P15 DoD）

> 适用：生产 compose 栈（`infra/docker/docker-compose.prod.yml`）。
> 原则：先止血再排查；所有动作留痕（时间 + 操作 + 结果）；恢复演练每季度一次（RTO 计时记录）。

## 0. 快速索引

| 症状 | 章节 |
|---|---|
| 5xx 飙升 / API 无响应 | §1 |
| MySQL down / 慢查询堆积 | §2 |
| 磁盘满 | §3 |
| 数据损坏 / 误删 | §4 恢复演练 |
| Redis 故障 | §5 |
| AI Worker 不可用 | §6 |
| 发布回滚 | §7 |
| 只读模式 | §8 |

## 1. API 5xx / 无响应

```bash
docker compose -f infra/docker/docker-compose.prod.yml ps     # 看 api 健康态
docker compose ... logs api --tail 200                        # ERROR 栈
docker compose ... restart api                                 # 血止：滚动重启（30s 优雅停机）
```
DB 连接池耗尽（日志 `Connection is not available`）→ §2 慢查询；
单纯内存 → 调 `JAVA_TOOL_OPTIONS -XX:MaxRAMPercentage` 后 `up -d api`。

## 2. MySQL

```bash
docker exec yanxi-mysql mysql -uroot -p$MYSQL_ROOT_PASSWORD -e \
  "SELECT id,user,state,time,LEFT(info,120) FROM information_schema.processlist ORDER BY time DESC LIMIT 10"
# 确认无误后杀长查询（记录 id 与理由）：
docker exec yanxi-mysql mysql -uroot -p... -e "KILL <id>"
```
慢查询日志已开（long_query_time=1）→ `docker exec yanxi-mysql sh -c 'tail -50 /var/lib/mysql/*slow*.log'`。

## 3. 磁盘满

```bash
df -h; docker system df
docker compose ... logs nginx --tail 1   # nginx 日志在卷 nginx-logs
# 轮转：logrotate 或临时 truncate（记录）
find backups -maxdepth 1 -type d | sort | head -n -14 | xargs rm -rf   # 超保留策略的备份
```

## 4. 恢复演练（季度执行 + 计时）

```bash
T0=$(date +%s)
# 4.1 建空库
docker exec yanxi-mysql mysql -uroot -p... -e "CREATE DATABASE IF NOT EXISTS yanxi_restore"
# 4.2 校验备份完整性
cd backups/<STAMP> && sha256sum -c MANIFEST.sha256
# 4.3 恢复
gunzip -c mysql-yanxi.sql.gz | docker exec -i yanxi-mysql mysql -uroot -p... yanxi_restore
# 4.4 对账（P13 工具指向恢复库或导入后比对行数）
T1=$(date +%s); echo "RTO=$((T1-T0))s"
```
**通过标准**：sha256 全过 + 行数对账一致 + RTO < 30min（单机规模）。记录到 `docs/ops/DRILL_LOG.md`。

## 5. Redis

Redis 仅承担队列/缓存（无持久业务状态）：`docker compose ... restart redis` 即可；
丢失影响 = 管线任务重投（ai_task 有 DB 账本幂等）。

## 6. AI Worker

AI 是增强层（§十）：worker 挂不影响核心刷题——验证 `/api/v1/ai/status` 返回 `workerUp:false`
且做题/错题/统计正常 → 观察 → `restart ai-worker`。生产 `YANXI_AI_ALLOW_MOCK=0`：
未配 Provider 时返回 409 AI_PROVIDER_NOT_CONFIGURED（预期行为）。

## 7. 发布回滚

```bash
docker tag yanxi/api:<上一版本> yanxi/api:latest   # 镜像级回滚
docker compose ... up -d api
# 数据库回滚：flyway 迁移不自动回退——按迁移文件手写 down 脚本（重大变更前先备份 §4）
```

## 8. 只读模式（事故期保护数据）

```sql
-- MySQL 全局只读（应用写请求将报错——通知用户「维护中」）
SET GLOBAL super_read_only = ON;
-- 恢复
SET GLOBAL super_read_only = OFF;
```

## 9. 告警通道（Prometheus+Grafana 属用户部署资源）

最小替代：cron 跑 `scripts/healthcheck.sh`（curl /healthz + 磁盘阈值）失败时邮件/webhook。
