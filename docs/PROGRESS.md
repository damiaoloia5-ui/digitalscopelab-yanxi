# 研析 YanXi · 开发进度记录（PROGRESS）

> 本文件是《项目总体规划与开发计划书》（PROJECT_MASTER_PLAN.md，下称"计划书"）0.3 节强制流程的执行载体。
> 规则：每个 Phase 结束必须更新本文件；每次重大设计变更（ADR）必须在此登记。
> 当前状态：**规划完成，等待确认** —— 未收到「计划书确认，开始开发。」前不得开始 Phase 0。

## 使用说明

- Phase 状态取值：`未开始 / 进行中 / 已验收 / 有条件通过（附偏差说明）/ 阻塞`
- 每个 Phase 验收后按模板追加记录，禁止删改历史记录（勘误追加说明行）。

## Phase 状态总览

| Phase | 名称 | 状态 | 开始日期 | 验收日期 | 备注 |
|---|---|---|---|---|---|
| — | 规划阶段 | ✅ 已完成 | 2026-09-20 | 2026-09-20 | 计划书 v1.0 完成，已确认 |
| 0 | 工程地基与规范落地 | ✅ 已验收 | 2026-09-20 | 2026-09-20 | check-all 全链路 ALL GREEN；遗留项见 TD-004（CI 远程执行待仓库推送） |
| 1 | 账号+考试体系+核心数据模型 | 未开始 | — | — | |
| 2 | 采集流水线 v1+审核质量门禁 | 未开始 | — | — | 前置：D2 决策 |
| 3 | Web 真题整卷训练 | 未开始 | — | — | |
| 4 | 专项训练体系 | 未开始 | — | — | |
| 5 | 随机训练+反记忆+组卷 | 未开始 | — | — | |
| 6 | 错题系统+学习记录基础 | 未开始 | — | — | |
| 7 | 公式与复杂内容高保真 | 未开始 | — | — | |
| 8 | AI 能力接入 | 未开始 | — | — | 前置：D1 决策 |
| 9 | 主观题与填空完整批改 | 未开始 | — | — | |
| 10 | 学习画像与推荐完整版 | 未开始 | — | — | |
| 11 | Windows 桌面端 | 未开始 | — | — | 前置：D9 决策 |
| 12 | Android 端 | 未开始 | — | — | |
| 13 | 离线与跨端同步 | 未开始 | — | — | |
| 14 | 运营后台强化 | 未开始 | — | — | |
| 15 | 生产部署/安全/监控/备份 | 未开始 | — | — | |
| 16 | Release Gate | 未开始 | — | — | |

## Phase 验收记录模板（复制使用）

```markdown
### Phase N 验收记录（日期）
- [ ] 计划书重读完成（当前 Phase + 关联章节清单：…）
- [ ] 前置 Phase DoD 复核结论：…
- [ ] 测试执行记录（逐项：名称 / 结果 / 失败处理）：
- [ ] 验收标准逐项自查：
- [ ] Scope Drift 检查：
- [ ] 架构偏离检查：
- [ ] 技术债新增/偿还：
- [ ] 下一 Phase 前置条件确认：
- [ ] 契约/迁移与实现一致性（CI 链接或截图）：
```

## ADR 变更登记

| ADR | 标题 | 日期 | 影响章节 | 状态 |
|---|---|---|---|---|
| [ADR-0001](adr/ADR-0001-技术栈版本锁定.md) | 技术栈版本锁定（Spring Boot 4.1.1 / Next 16 / TS 5.9.3 等，含 SB4 实测差异与环境事实） | 2026-09-20 | 30（新增 30.1） | Accepted |

## Phase 0 验收记录（2026-09-20）

**计划书重读**：开工前重读 0/29/30/31/34–36/39/42/44–48 章及 49 章 DoD；结项前重读 Phase 0/Phase 1 章节。✅

**测试执行记录**（`bash scripts/check-all.sh`，ALL GREEN，exit 0）：

| 检查 | 结果 |
|---|---|
| pnpm install --frozen-lockfile | ✅ 通过（lockfile 一致） |
| 前端 ESLint（根 flat config） | ✅ 0 违规 |
| 前端 typecheck（tokens/web/admin） | ✅ |
| 前端测试（Vitest） | ✅ 8/8（tokens 5 + web 2 + admin 1） |
| 前端构建 | ✅ Next 16.3.5(Turbopack) + Vite 8.3.0 |
| OpenAPI 静态校验 | ✅ 1 路径（/healthz） |
| Java mvn verify | ✅ BUILD SUCCESS（39s） |
| — Spotless/Checkstyle | ✅ 全模块通过（spotless:apply 后 0 违规） |
| — ResultTest | ✅ 3/3 |
| — HealthControllerWebTest | ✅ 1/1 |
| — ModuleBoundaryArchTest | ✅ 2/2（internal 封装 + common 纯净度规则生效） |
| — DevEnvironmentIT | ✅ 4/4（Testcontainers 真实执行：MySQL 8.4 容器 + Flyway V1 应用 + Redis 7.4 读写 + /healthz + springdoc 导出与静态契约一致） |
| Python ruff | ✅ 0 违规 |
| Python pytest | ✅ 5/5 |
| docker compose up（dev） | ✅ 三容器 healthy（mysql 8.4 / redis 7.4 / minio quay RELEASE.2025-09-07；mysqladmin alive、redis PONG、minio 控制台 200） |

**验收标准逐项自查**（对照计划书 48 章 Phase 0）：

- [x] 一条命令 `pnpm dev:up` 拉起完整 dev 环境（MySQL/Redis/MinIO 全 healthy；compose 凭据全部来自 .env，零内置口令）
- [x] 一条命令 `bash scripts/check-all.sh` 跑全量 lint+test（等价 CI 全链路，ALL GREEN）
- [x] CI 对空提交全绿 → **本地等价已验证**；远程 Actions 未执行（用户禁止自动创建远程仓库，TD-004 登记，推送后首个 PR 验证）
- [x] 版本锁定表写入计划书 30.1 + ADR-0001
- [x] Monorepo 骨架/git/契约/env/doctor/PROGRESS/ADR/TECH_DEBT 全部建立
- [x] `make doctor` 风险项 → 以跨平台 `bash scripts/doctor.sh` 落地（Windows Git Bash 实测）

**Scope Drift 检查**：无。未实现任何业务功能（无登录/无业务表/无业务端点）；desktop/mobile/types 等仅 README 占位，符合 Phase 0 范围。dev:up 端口与 MinIO 源两处调整属基础设施适配，已记录 ADR-0001。

**架构偏离检查**：无。模块划分/包结构/api-internal 边界/契约位置与计划书 31/32 章一致，ArchUnit 已强制。

**技术债**：TD-001 已偿还（MinIO 锁定 tag 并迁 quay.io）；TD-002/003/004 保留（触发条件见 TECH_DEBT.md）。

**下一 Phase 前置条件确认**：Phase 1（账号+考试体系+核心数据模型）依赖 = Phase 0 全部产出 ✅；无阻塞性 Deferred Decision（P1 不触发 D1–D11；知识树内容为 P1 内工作）。

**遗留问题**：

1. TD-004：CI 工作流未经真实 GitHub Actions 执行（需用户创建远程仓库后推送验证；本地 check-all 已等价覆盖）。
2. 开发机 Java 为 JDK 21.0.11、Maven 经本地 tools/ + mvnw 双通道，新环境首次运行 `scripts/doctor.sh` 引导。

## 遗留问题与偏差跟踪

| # | 描述 | 引入于 | 状态 | 处理 |
|---|---|---|---|---|
| （暂无） | | | | |
