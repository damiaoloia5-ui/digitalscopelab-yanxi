# 研析 YanXi · 考研真题智能训练平台

> 生态当前状态与本轮验收边界：[工作区当前状态](../../docs/ECOSYSTEM_CURRENT_STATE.md)（2026-10-08）；历史记录不代表今天的生产状态。

> 以历年真实考研真题为核心资产的智能训练平台。规划文档：[`docs/PROJECT_MASTER_PLAN.md`](docs/PROJECT_MASTER_PLAN.md)（开发唯一最高规划），进度：[`docs/PROGRESS.md`](docs/PROGRESS.md)。
> 产品阶段记录见 `docs/PROGRESS.md`；该历史记录的顶部与阶段表仍需逐项对账，不能用旧 Phase 0 标签代表当前实现。生态接入状态见工作区 `docs/ECOSYSTEM_CURRENT_STATE.md`，生产题库覆盖本轮未核验。

## 初始目录规划（历史示例，当前实现以源码为准）

```
apps/
  web/            Next.js 用户端（Phase 0：空壳）
  admin/          管理后台 React+Vite（Phase 0：空壳；AntD 于 Phase 1 引入）
  desktop/        Electron（Phase 11 建）
  mobile/         Expo/React Native（Phase 12 建）
packages/
  tokens/         设计令牌（TS + CSS 变量，多端共享）
  types|api-client|domain|practice-engine|ui|ui-mobile/   （随对应 Phase 建设）
services/
  api/            Java 21 + Spring Boot 模块化单体（Maven 多模块 + mvnw）
  ai-worker/      Python 3.12 + FastAPI（uv 管理；Gateway 接口骨架）
infra/
  docker/         开发环境 compose（MySQL 8.4 / Redis 7.4 / MinIO）
  nginx/          （Phase 15）
docs/             计划书 / PROGRESS / ADR / OpenAPI 契约
scripts/          doctor / check-all / openapi 校验 / 本地启动
.github/          CI（GitHub Actions）
```

## 快速开始（本地开发）

```bash
# 1) 环境预检（缺失 .env 时会自动从 .env.example 复制占位版，请按需修改）
bash scripts/doctor.sh

# 2) 启动基础设施（MySQL 8.4 / Redis 7.4 / MinIO）
#    注意：MySQL 映射宿主 13306（3306/3307 常被本机服务或其他项目占用）；Redis 6379；MinIO 9000/9001
pnpm dev:up
# 3) 一键全量检查（前端 lint/typecheck/test/build + 契约校验 + Java mvn verify + Python ruff/pytest）
bash scripts/check-all.sh
```

凭据一律走环境变量（`.env`，不入库）；数据库/Redis 连接由 `SPRING_DATASOURCE_*`、`REDIS_*` 注入。

## 版本基线

见 `docs/adr/ADR-0001-技术栈版本锁定.md` 与计划书 30.1 节。要点：Java 21 / Spring Boot 4.1.1 / MyBatis-Plus 3.5.17（boot4 starter）/ Testcontainers 1.21.4 / TS 5.9.3 / Next 16 / pnpm 11 / Python 3.12（uv）。

## 开发纪律（摘要）

- 每个 Phase 开始前/结束后必须重读计划书并更新 PROGRESS（计划书 0 章）。
- API-first：先改 `docs/api/openapi.yaml`，后实现。
- schema 变更只经 Flyway；SQL 一律参数绑定；密钥零硬编码。
