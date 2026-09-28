# Staging 验证报告（RP-5 · 2026-09-28）

> 栈：`infra/docker/docker-compose.staging.yml`（生产等价配置，本机运行）。
> 入口：Nginx :80（Web 反代 + API 反代 + 限流/CSP）。AI Provider 默认关闭（YANXI_AI_ALLOW_MOCK=0）。

## 逐项结果

| 项 | 结果 | 证据 |
|---|---|---|
| Clean deploy（7 容器全栈冷启） | ✅ PASS | healthy ~5s（等待循环首轮命中） |
| Flyway 全量迁移（空库→22 条 history 至 V770） | ✅ PASS | staging 库 flyway_schema_history 计数 |
| 注册/登录/做题/交卷（经 Nginx 入口） | ✅ PASS | sessionId=2104488956812128258；视图 answer 泄漏=False（RP-2 修复在 staging 生效） |
| 同步 push（SESSION_STATE accepted） | ✅ PASS | staging 库实收 |
| AI 状态：workerUp=true / realProvider=False / AI_ENABLED=False | ✅ PASS | /api/v1/ai/status |
| API 容器重启恢复 | ✅ PASS | 20s 后 /healthz UP |
| MySQL + Redis 重启恢复 | ✅ PASS | 重启后 /healthz UP |
| MinIO 重启恢复 | ✅ PASS | Up |
| Worker 重启恢复 | ✅ PASS | Up |
| 备份 → 恢复到空库（yanxi_restore） | ✅ PASS | users 5=5 / attempts 1=1；RTO=3s |
| 资源快照（稳态） | ✅ 记录 | api 446MB / mysql 474MB / web 376MB / 其余 <100MB；CPU 均 <2% |

## 未覆盖（如实）

- HTTPS：本机无证书（TLS 块已备，用户证书后启用）。
- 上传 PDF 全链（需 REVIEWER 令牌经 Nginx multipart——组件齐备，随内容运营批次一并验）。
- 三天连续运行/压测：需长时间窗口与生产规格资源（登记 RELEASE_CHECKLIST 为 DEFERRED）。
- Qdrant：未启用（D3，Vector Flag 关）。

## 环境事实

- redis command 必须数组形式（`--requirepass $VAR` 字符串形式会把后续 flag 当口令的一部分）——staging 与 prod compose 均已修正。
- 基础镜像拉取受限时用本地已有（eclipse-temurin:21-jre / node:24-slim / python:3.12-slim）。
