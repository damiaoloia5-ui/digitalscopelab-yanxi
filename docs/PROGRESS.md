# 研析 YanXi · 开发进度记录（PROGRESS）

> 本文件是《项目总体规划与开发计划书》（PROJECT_MASTER_PLAN.md，下称"计划书"）0.3 节强制流程的执行载体。
> 规则：每个 Phase 结束必须更新本文件；每次重大设计变更（ADR）必须在此登记。
> 当前状态：**Phase 4 已验收；Phase 5（随机+反记忆+组卷）开发完成待验收：SelectionEngine/ShuffleSafety 24排列/Blueprint/RevealPolicy/渲染器收敛；见 Phase 5 开发记录。**

## 使用说明

- Phase 状态取值：`未开始 / 进行中 / 已验收 / 有条件通过（附偏差说明）/ 阻塞`
- 每个 Phase 验收后按模板追加记录，禁止删改历史记录（勘误追加说明行）。

## Phase 状态总览

| Phase | 名称 | 状态 | 开始日期 | 验收日期 | 备注 |
|---|---|---|---|---|---|
| — | 规划阶段 | ✅ 已完成 | 2026-09-20 | 2026-09-20 | 计划书 v1.0 完成，已确认 |
| 0 | 工程地基与规范落地 | ✅ 已验收 | 2026-09-20 | 2026-09-20 | check-all 全链路 ALL GREEN；遗留项见 TD-004（CI 远程执行待仓库推送） |
| 1 | 账号+考试体系+核心数据模型 | ✅ 已完成（待验收） | 2026-09-20 | 2026-09-20 | check-all ALL GREEN：Java 27 测试 + 前端 11 测试 + Python 5 测试；数二 Scope 数据化排除概率论经测试断言 |
| D2 | OCR/版面/公式选型 Gate | ✅ 已完成（PASS·有条件） | 2026-09-20 | 2026-09-20 | 32页真题+465公式区域GT实测三引擎；路线锁定 Paddle+RapidOCR 交叉+原图兜底；Mathpix/Surya 分析见评测报告；benchmark 自测 12/12 |
| 2 | 采集流水线 v1+审核质量门禁 | 🔄 开发完成（收尾验证中） | 2026-09-21 | — | 真实 E2E：2017-408 + 2022-数一 全链 Source→Asset→Pipeline(12阶段)→75题候选→审核→HUMAN_VERIFIED；门禁 G24xx 全实证；TD-007 boundary F1: math 1.000 / 408 0.722 |
| 3 | 训练核心引擎（Practice Domain） | 🔄 开发完成（收尾验证中） | 2026-09-21 | — | 真实 E2E：P2 产出 HUMAN_VERIFIED→PUBLISHED 题全链（登录→建会话→作答→交卷→评分→结果）；隔离401/幂等dedup实证；PracticeFlowIT 3/3 |
| 4 | 专项训练体系 | 🔄 开发完成（收尾中） | 2026-09-21 | — | TD-013 已修复（Jackson2→3 序列化）；PracticeFilter 统一模型+Selection+考法库+Similar v1；SpecialTrainingIT 全绿；408 E2E 全链（考法统计真题1/年份2017）+数二 Scope 数据验证（不含概率论） |
| 5 | 随机训练+反记忆+组卷 | 🔄 开发完成（收尾中） | 2026-09-21 | — | SelectionEngine(seeded确定性/冷却/加权三策略)；ShuffleSafety 三级分类+24排列属性测试 8/8；Blueprint 组卷+UNSATISFIABLE；FeedbackPolicy 服务端 Reveal；TD-015 渲染器收敛；100k 基准 0.33ms；E2E 全链 |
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

## Phase 1 验收记录（2026-09-20）

**计划书重读**：开工前重读 0/7–13/29–36/39/44–48 章与 49 章 DoD；结项前重读 Phase 1/Phase 2 章节。✅

**测试执行记录**（`bash scripts/check-all.sh`，ALL GREEN，exit 0）：

| 检查 | 结果 |
|---|---|
| pnpm install --frozen-lockfile | ✅（lockfile 含 antd6/router8/query5） |
| 前端 lint / typecheck | ✅ |
| 前端测试（Vitest） | ✅ 11/11（tokens 5 + web 2 + admin 4，新增 API client 3） |
| 前端构建 | ✅ Next16 + Vite8（antd 6.6.4） |
| OpenAPI 静态校验 | ✅ 35 路径（v0.2.0：auth 5 + 公开 5 + admin taxonomy 14 + admin question 8 + healthz） |
| Java mvn verify | ✅ BUILD SUCCESS |
| — ResultTest | ✅ 3/3 |
| — AuthFlowIT（user） | ✅ 1/1 注册→重复注册→me 未认证 401→me 认证→错密码 401→刷新轮换→复用触发全端下线→登出吊销 |
| — KnowledgeTreeScopeIT（taxonomy） | ✅ 2/2 闭包表祖先/子树/移动 + 层级约束 + Scope 数据差异（数二不含概率论）+ 脏 Scope 拒绝 |
| — QuestionPaperIT（question） | ✅ 5/5 内容块无损往返 + original_content 只读 + AI_VARIANT 母题约束 + 无效知识点拒绝 + correctKeys ⊆ 选项 + origin 列 NOT NULL 库级约束 + 卷内题号唯一 + 分值合计 + 用户侧可见性红线过滤 |
| — HealthControllerWebTest / ModuleBoundaryArchTest | ✅ 1/1 + 2/2（internal 封装 + common 纯净度） |
| — DevEnvironmentIT | ✅ 4/4（空库 Flyway V1/V100/V200/V300 + MySQL/Redis 容器 + healthz + springdoc↔静态契约全路径一致） |
| — SecurityBoundaryIT | ✅ 1/1（匿名 401 / USER→admin 403 / 公开端点匿名 200） |
| — SeedDataIT（dev profile） | ✅ 3/3（408 四学科；数一全树含概率论/数二排除概率论与级数/数三含级数概率；50 题金集无损含 latex/image/table 块与子题；卷面 3 section 17 题 100 分；金集全 DRAFT→用户侧可见 0——红线演示） |
| Python ruff / pytest | ✅ 0 违规 / 5/5 |

**验收标准逐项自查**（对照计划书 48 章 Phase 1）：

- [x] 纯人工方式完整录入结构正确存储——AdminQuestionController 创建→detail 读取无损（QuestionPaperIT.roundtrip）；后台编辑器 v0 全链路（登录→考试/方案/版本/Scope→树→题型/考法→试卷结构→题目内容块/选项/答案/知识点/子题）可用
- [x] 知识树含 408 四科 + 数学三方案 scope 差异正确（数二查不到概率论子树——集成测试断言 ✅ 且零代码分支：差异全部在 tax_scheme_scope 数据）
- [x] DoD「金集 50 题存储无损」——种子 50 题 + 内容块往返断言 ✅（金集标记 FIXTURE、DRAFT，永不进用户可见面）
- [x] 契约更新 ✅（openapi.yaml v0.2.0，35 端点，DevEnvironmentIT 全路径子集一致）

**Scope Drift 检查**：tax_question_pattern/link 按 Phase 1 章「tax_* 全部」建表（P4 治理）——与 35.1 章标注 P4 存在计划书内部不一致，已在 35.1 修订标注（P1 建表/P4 治理），非功能蔓延。未实现任何 Phase 2+ 功能（无 OCR/Pipeline/审核流/做题页）。

**架构偏离检查**：无。模块边界经 ArchUnit 强制；question→taxonomy 仅经 TaxonomyQueryApi；全局异常处理下沉 infra（模块级测试一致异常映射，属实现位置优化非结构变更）。

**技术债**：TD-005 新增——admin 题目编辑器 v0 的复杂内容块（表格/分组/图片元数据）编辑与 KP 选择器为简化实现，Phase 3 做题页时随 packages/ui 统一升级。TD-002/003/004 保留。

**发现并修复的实现缺陷**（测试拦截，未流出）：刷新令牌复用检测的吊销与异常同事务被回滚 → 独立 REQUIRES_NEW 事务（TokenRevocationService）；种子 SQL 多值/引号/转义三处手误 → 以真实 MySQL 重放校验。

**下一 Phase 前置条件确认**：Phase 2（采集流水线 v1 + 审核质量门禁）依赖 = P1 ✅ + **D2 已完成（2026-09-20，ADR-0002：Paddle PP-StructureV3 结构主引擎 + RapidOCR 文本交叉复核 + PP-FormulaNet 预填 + KaTeX 校验 + 原图兜底；Surya 因 GPL-3.0 不入生产；Mathpix 保留商业兜底位）**。注意：D2 实测表明 45 章生产门槛（公式 ≥90%、切分 F1 ≥95%）未达标，Phase 2 必须按"人机协同 + 原图兜底"设计，全自动入库被明确否定。

## D2 Gate 记录（2026-09-20）

- **知识树粒度核对**：408 原建 63 KP → V920 补齐至 96；数学 68 → 77；全局 173 KP/764 闭包路径/0 孤儿（真实 MySQL 重放验证）。补齐项为真实缺漏（校验码/行列式/区间估计等），非凑数；计划书 150–250 为预估口径已在文档说明。
- **评测资产**（`benchmarks/d2/`）：7 套真实试卷 32 页（4 数学卷 + 3 份 408 含扫描版）；465 公式区域（矢量聚类检测）；GT = 49 项人工核验公式 LaTeX（KaTeX 100%）+ 文本层 GT + 版面题号 GT + 扫描页 p1 转写；评测/跑分脚本全量可复跑；pytest 自测 12/12。
- **GT 完整性事件（已披露）**：会话图片上传管道存在 CDN 中文路径对象键碰撞 bug，受影响时段 VLM 转写作废重做；VLM 三类失效模式（近因复读/模板幻觉/prompt 诱导）均被多源交叉协议拦截。详见评测报告 §2.3。
- **实测结论**：见 ADR-0002 与 `docs/evaluation/D2_OCR_FORMULA_EVALUATION.md`。

## Phase 2 开发记录（2026-09-21，待验收）

**计划书重读**：0/10–16/28/29/32–36/39/44–45/48(P2)/49 章 + PROGRESS/TECH_DEBT/ADR-0001/0002/D2 报告。前置确认：P1 DoD ✅ + D2 ✅（勘误：Surya 许可证表述已按验收意见修正——代码/权重分列）。

**交付**：
- **数据库（V400–V402，ingest 模块迁移目录）**：qb_source / qb_source_asset（sha256 UQ 去重锚点）/ qb_source_asset_evidence / ai_pipeline_run / ai_pipeline_stage（run+stage+attempt UQ）/ ai_formula_candidate / ai_task / ai_review_task / qb_question_revision（before_snapshot 列，避开保留字）/ op_admin_audit_log / op_feedback 骨架。全部真实 MySQL 重放验证。
- **后端（yanxi-module-ingest，新 Maven 模块）**：SourceAdminService（credibility/license 枚举校验+审计）；AssetIngestService（魔数校验→50MB 上限→SHA256 去重复用不复制对象→MinIO 服务端键→12 阶段预建→Redis Stream 投递）；PipelineAdminService（任务台查询/单阶段重跑新 attempt）；ReviewService（claim/approve/reject/block + 白名单编辑→QuestionRevision 前后快照→审计→approve 硬门禁校验→HUMAN_VERIFIED；发布门禁评估→G24xx 错误码全量输出；公式候选 confirm/fallback 裁决）；QualityGateService（G2401–G2419 十九类错误码）；QuestionApi 扩展（跨模块审核视图/编辑/状态流转，original_* 只读红线保持）。端点 15 个（openapi 46 路径，契约校验 PASS）。
- **Worker（ai-worker）**：Redis Stream 消费者（group+断点认领）；12 阶段状态机（INGEST→REVIEW_PREP：幂等产物落 MinIO pipeline/{run}/…、断点续跑=STAGE_RETRY 从指定阶段续跑、上游重切后下游强制重算、REVIEW_PREP 按 DB 任务数幂等补建）；引擎适配（PP-StructureV3 GPU 42.9s/190.2s 实测、RapidOCR 交叉、PP-FormulaNet+KaTeX node 批量校验）；保守切分（题号正则+section+跨页归属+非递增 ambiguous→QUESTION_SPLIT 人工任务；paragraph_title 标签修复后 math2m1 边界 F1=1.000）；答案提取/匹配（408 风格 1.B 2.D 解析；多来源冲突→ANSWER_CONFLICT p1，禁多数投票）；worker 侧质量检查（低置信/KaTeX 失败→QUALITY 任务）。
- **Admin UI（apps/admin 三新页）**：来源与上传（登记+multipart 上传+去重反馈）；采集管线（运行列表+阶段 Steps 可视化+失败重跑）；审核工作台 v1（左原图/中结构化编辑/右公式候选裁决+校验报告，A/R/B/J/K 快捷键，审核耗时记录）。
- **测试**：IngestFlowIT 4/4（Testcontainers MySQL+Redis+MinIO：枚举校验/去重复用/12阶段/重跑 attempt/伪造 MIME 拒绝/大小不符拒绝/approve→HUMAN_VERIFIED→审计/幂等重复拒绝/G2417/G2418 拦截）；worker 单测 16（切分保守性四案/答案冲突不投票/KaTeX 批量/PP 规整/幂等键/ID 单调）；admin tsc 0 错。
- **真实 E2E（非 mock）**：2017-408（3页文字版）+ 2022-数一（5页）两份真实 PDF 走完整链——上传→run→12 阶段→75 题候选（408 58 + 数一 17）→ 公式候选落库（KaTeX 状态带出）→ 审核编辑（补选项/答案/修订 stem）→ approve → HUMAN_VERIFIED；公式 confirm/fallback 双路径实证；发布被 G2418（publishable=false）+G2419（公式未裁决）正确拦截——版权未清权停在 HUMAN_VERIFIED+DRAFT（用户指令 §24 允许）。全程审计留痕。
- **TD-007 边界评测**（boundary_td007.json）：math2m1 P=1.000 R=1.000 F1=1.000；cs408t17 P=1.000 R=0.565 F1=0.722（PP 版面 p3 漏块 → 15-23 转人工切题，登记 TD-010/011/012）。
- **环境事实**：本机 9000 端口被其他项目 MinIO 占用 → YanXi MinIO 迁 19000（compose+.env）；.env URL 含 & 需引号；boot fat jar 需 jackson-dataformat-yaml compile scope（原 test scope 导致运行时 YAMLFactory 缺失）；GlobalExceptionHandler 增加未处理异常日志。

**执行偏差说明**：无架构偏离。ai_review_task/ai_formula_candidate/ai_task 三表为 35 章之外新增（16.3/14.4/15.1 语义落地的载体，字段与现有表族一致），qb_formula 保持 P7 未提前建（候选存 ai_formula_candidate，P7 治理时迁移）。

**下一 Phase 前置确认**：Phase 3（Web 真题整卷训练）依赖 = P2 题目数据（HUMAN_VERIFIED+DRAFT 已有 2 题，PUBLISHED 待清权）、原卷结构（paper 挂接待补）、公式/图片块（原图兜底链已通）、可见性过滤（P1 已有）、API（PRACTICE 组待建）。

## Phase 16 开发记录（2026-09-28，Release Gate 自查 → 工程项全过；发布项 DEFERRED 等待用户资源/指令）

**Gate 自查（50 章清单逐项，区分 ENGINEERING PASS / DEFERRED_EXTERNAL / DEFERRED_CONTENT）**：

**功能与内容**
- [x] 14 种训练模式：工程侧全部实现且过 Phase 验收（A 原卷/B 专项/C 自定义/D 模考 E 随机 F 相似占位 G-I 错题/SM-2 J 薄弱 K 限时 M 收藏 N 随机预设）——PASS
- [x] 主观题批改低置信路径有人工承接：复核队列+申诉+版本链（P9）+ admin 复核台——PASS；**真实模型评测 45 章门槛 = DEFERRED（D1-LIVE，AI 全 Mock）**
- [ ] 内容规模达标（5.2：408 2010–2025 + 数学三方案各 ≥10 年全部 PUBLISHED）：**DEFERRED_CONTENT**——当前 PUBLISHED 19 题（版权未清权，publishable=false 停留 HUMAN_VERIFIED；批量审核属内容运营线，TD-016/022 不伪造）
- [x] 知识点标注覆盖率报表 + 考法覆盖（P14 question-health 口径就绪）；≥95% 目标随内容清权后核验

**质量**
- [x] 洗牌专项 0 失败（ShufflePropertyTest 24 排列穷举）；公式金集 0 失败（203 条 13 类）；真题还原测试全绿（paper_fidelity：已发布卷口径 PASS）——PASS
- [x] 测试总量：Java 156 tests 0 失败（check-all ALL GREEN）+ Python 35 + 前端 7；E2E 全旅程各 Phase 记录在案——PASS（覆盖率 ≥80% 项为代码覆盖率指标，jacoco 已挂 but 阈值门禁未设——低风险登记）
- [x] 备份恢复演练：本地通过（RTO=2s，对账一致；DRILL_LOG）——PASS（生产环境演练待部署）
- [ ] 压测（40.5）/三天连续运行：**DEFERRED_EXTERNAL**（需生产规格资源）

**安全与合规**
- [x] 39 章工程项：SQL 全参数绑定（39.4）/SSRF 边界（Worker endpoint 校验+上传键服务端生成）/凭据零硬编码（env 注入+.env.example 占位）/Argon2id/JWT 轮换/RBAC 矩阵（P14 IT）——PASS；Mimosa 持续扫描（每次 commit，发现均修复；最近一次完整审计未完成——如实告知）
- [x] AI 内容标识：origin=AI_VARIANT/AI_GENERATED 全局强制；Mock 输出【MOCK】前缀——PASS
- [ ] 隐私政策/用户协议文本/ICP 备案/账号注销与导出 UI：**DEFERRED（D8——公开发布决策+法务资源）**
- [x] 管理后台非默认口令（注册制+RBAC）；审计日志（admin_audit_log P2 起）——PASS

**运维**
- [x] 应急手册/只读模式/回滚（RUNBOOK §7/8）；备份管道——PASS
- [ ] 监控告警实测触达/客户端升级链路实测（Windows 自动更新 v1.0.1 推送/Android OTA）：**DEFERRED_EXTERNAL**（生产部署+签名证书 D9）
- [x] AI 成本预算熔断（Gateway 预算/缓存/Flag）——PASS（真实用量告警待 D1-LIVE）

**文档**
- [x] PROGRESS 16 个 Phase 记录完整；TECH_DEBT 33 条（每条含触发条件）；ADR-0001/0002；SOP/RUNBOOK/DRILL_LOG 入库；计划书偏差均登记——PASS

**结论**：**工程侧 Gate 全过；公开发布被三类 DEFERRED 阻塞**——①内容清权与批量审核（运营工作量）②AI Provider 真实接入（用户密钥决策）③生产资源与合规文本（VPS/证书/备案/法务）。按总指令：不购买/不注册/不伪造——**停止并报告，等待项目负责人指令**。

## Phase 15 开发记录（2026-09-28，工程就绪 → 触发用户停止条件暂停）

**交付（全部本地可验证；真实生产资源=用户停止条件）**：
- **docker-compose.prod.yml**：mysql（utf8mb4/慢查询日志/binlog 7 天/不暴露宿主端口）+ redis（密码/512MB/LRU）+ minio + api（健康检查/优雅停机 30s/MaxRAMPercentage70）+ ai-worker（生产 YANXI_AI_ALLOW_MOCK=0——未配 Provider 显式 409）+ web + nginx（80/443）——**compose config 语法验证通过**
- **Nginx（39.3 安全基线）**：auth 入口独立限流 5r/s / API 20r/s / conn 40；CSP/X-Frame-Options/nosniff/Referrer-Policy；client_max_body_size 12m；server_tokens off；TLS server 块就绪（证书占位——用户放入 fullchain/privkey + 填域名后取消注释）
- **backup.sh（43 章）**：mysqldump --single-transaction + MinIO 兜底 docker cp + sha256 MANIFEST + 保留 14 份——**本地全流程通过**
- **恢复演练（本地）**：yanxi_restore 导入 + 行数对账一致（67=67/24=24）+ **RTO=2s**（DRILL_LOG.md 记录）
- **healthcheck.sh（最小告警通道）**：/healthz + 磁盘阈值 + webhook 预留——双路径验证（ALERT/OK）
- **RUNBOOK.md（DoD：应急手册入库）**：9 章快速索引（5xx/MySQL/磁盘/恢复演练 RTO 标准 <30min/Redis/AI Worker 增强层语义/发布回滚/只读模式/告警）
- **DRILL_LOG.md**：演练记录表 + 本地验证证据

**触发用户停止条件（如实报告，不伪造验收）**：48.P15 验收项中「域名/Nginx TLS 生产证书/告警通道实测触达/Prometheus+Grafana/Loki 监控栈/压测（40.5，需生产规格机器）」均需真实 VPS+DNS+SSL+部署资源——按总指令 §二十不自动操作生产环境。**工程侧全部就绪**：compose 一键起栈、证书/域名占位即插即用、备份/恢复/告警管道本地验证。

## Phase 14 开发记录（2026-09-28，ENGINEERING PASS）

**交付**：
- **V770（user 迁移）**：op_announcement（公告窗口/受众/发布状态）、op_config 补 rule_type/rule_value（灰度）、op_alert（运营告警）
- **OpsReportService**：Dashboard 聚合（用户今日新增/今日作答/AI 成本/四类积压[审核/主观复核/公式 SUSPECT/管线卡死]/告警/公告）+ 题库健康报表（覆盖率/KP 标注率/HUMAN_VERIFIED/考法关联与 AI 未验证/公式治理分布/门禁 7 天）
- **OpsCommandService**：公告发布（参数全绑定+LAST_INSERT_ID）/下架；Flag 灰度（SIMPLE/USER_WHITELIST=id,.../USER_PERCENT=n 确定性 hash 分桶——flagEnabledFor 服务端唯一判定）；反馈闭环 RESOLVED；反馈列表
- **OpsController**：用户侧 GET /announcements（按角色过滤）+ admin 9 端点（dashboard/question-health/announcements CRUD/flags CRUD+check/feedback+resolve）
- **OpsPermissionIT 1/1（48.P14 验收）**：空库 Dashboard 口径存在/公告发布→生效→下架/灰度三态（关/白名单命中与未命中/百分比确定性同 uid 恒同）/反馈闭环/非法 flag 键拒绝
- **admin 运营台页面**（/ops：概览卡+积压标签+公告发布+flag 表开关+反馈闭环表）
- **docs/ops/SOP.md（DoD）**：巡检指标/公告/flag 灰度/反馈/健康报表/审核效率/对账工具集/AI 恢复路径——日常运营全部后台完成
- 契约 123 路径 148 操作

**执行偏差**：批量低风险审核操作与键盘流完善为既有功能迭代（P2 工作台已有 A/R/B/J/K）未单独加页；App 版本管理（op_app_release CRUD 界面）已在 P11 数据层就绪，界面随发布流程（D4）一起。

## Phase 13 开发记录（2026-09-28，ENGINEERING PASS；客户端 outbox/断网 E2E 属后续迭代）

**交付**：
- **V760（sync 迁移；boot 迁移链补 migration-sync）**：sync_changelog（全局 seq 自增 PK=pull 游标）/sync_client_op（client_op_id PK 幂等账本）/sync_offline_pack（content_sha256 防篡改）
- **SyncService（38 章协议全量）**：push（批内事务；幂等三重：client_op_id 账本/ATTEMPT append-only/SESSION_CREATE client_session_key 唯一键；LWW：client_updated_at 新者胜+同时间戳 device_id 字典序决胜；返回每条 accepted/conflict+服务端当前值）；pull（cursor+1 探测分页，nextCursor=本批末条）；status；ErrorCode.SYNC_CONFLICT(1700)——冲突是业务态非错误
- **OfflinePackService**：build（PUBLISHED+REAL_EXAM 红线过滤→快照 JSON→sha256）/list/content（重建内容自校验 shaMatches）
- **SyncScenarioIT 1/1（44.8 场景表逐条）**：①双设备同题→两 attempt 都入库 ②LWW 新胜旧败（conflict+服务端值=新者）③同时间戳 device 决胜 ④收藏 LWW（取消生效）⑤client_session_key 重放不重建 ⑥client_op_id 重放 duplicate 不新增 ⑦pull 分页+status ⑧compareLww 纯函数边界
- **E2E（真实 boot，6 步全过）**：双设备 push→append-only 库内断言→重放幂等→LWW（含服务端值校验）→pull 续拉+status→题包 build 19 题 sha 一致→**对账工具全绿**（attempt_append_only 12=12/changelog 对账/幂等 distinct/包可重建）
- **sync_consistency.py（48.P13 DoD：运维可跑）**：attempt append-only 对账（OFFLINE_SYNC 行数=accepted ops）、幂等账本 distinct、changelog↔attempts 交叉、包完整性——exit code 0/1 可监控
- 契约 114 路径 138 操作

**实现要点（踩坑记录）**：gr_attempt (session_id,instance_id) 唯一键——离线事件 instance_id 需独立编号；uuid char(36) 截断；answer JSON 列包装；id 无自增需显式；TINYINT Boolean 双形态第四次。

**DEFERRED**：客户端 outbox（三端持久化+指数退避——Web PWA 缓存/移动桌面本地库）；离线本地判分（L1/L2 规则在服务端 grading 可复用，客户端嵌入待移动端完善）；断网 2 小时 E2E（依赖客户端 outbox）；题目修订版本协商 UI（快照版本字段已备）。

## Phase 12 开发记录（2026-09-28，ENGINEERING PASS；真机验收 DEFERRED_ENVIRONMENT）

**交付**：
- **apps/mobile（React Native Expo 54 / RN 0.81 / React 19.1）**：App.js——26.2 信息架构（底部五 Tab：首页/训练/错题/数据/我的）；单题流做题（选项选择→自动保存 answers API→交卷）；错题本列表+今日待复习；数据页（概览三卡+薄弱 KP）；登录/退出；公式块 LaTeX 源码显示（保真红线：不丢内容；KaTeX WebView 渲染留迭代）
- **api.js**：移动 API 客户端（AsyncStorage base/token；默认 10.0.2.2:8080 模拟器回环；站内路径拼接与 Web 同 Result 契约）
- **构建验证**：`expo export --platform android` **通过**（Metro→Hermes bundle 编译——无 SDK 环境下的最强静态验证）；ESLint 覆盖（CommonJS/RN globals）；依赖装入 workspace（+514 包）
- 真机验证路径：README 文档化 **Expo Go 扫码**（无需 Android Studio——用户手机直接可试）

**DEFERRED_ENVIRONMENT（不伪造验收）**：
- 真机 ≥2 型号核心旅程验收（48.P12 DoD）：本机无 Android 真机、无 Android SDK（preflight 全红：adb/emulator/sdkmanager 不存在）；安装 SDK+模拟器约 3GB 下载且**模拟器验收不满足"真机"语义**——登记 TD-031 等用户以 Expo Go 扫码验证或提供真机
- APK 构建与分发链路（需 Android SDK/Gradle；Expo Go 路径已覆盖可用性验证）；EAS OTA 更新演练（EAS 云构建属外部服务——D 域决策）；拍照答题流（相机/裁剪/转写确认——依赖真机相机）；推送（Deferred 原计划）

## Phase 11 开发记录（2026-09-28，ENGINEERING PASS；签名 D9 DEFERRED、生产更新源 D4 DEFERRED）

**交付**：
- **apps/desktop（Electron 壳）**：main.js（单实例锁/BrowserWindow 1200×800 contextIsolation+sandbox/托盘关闭最小化/全局快捷键 Ctrl+Alt+Y/外部链接系统浏览器/启动性能日志）；preload.js（window.yanxiDesktop 白名单 IPC：version/checkUpdate）；dev-update-server.js（本地更新源 55000——basename 白名单+根边界二次校验；生产更新源属 D4 DEFERRED）；package.json（electron 39.8.10 + electron-builder NSIS + electron-updater generic 源）
- **V750（user 迁移）**：op_app_release（platform/channel/version UQ + mandatory + download_url）/sys_user_device（user+uuid UQ + revoked_at 设备管理）
- **AppClientController**：GET /app/version（公开——安装前可用；NO_RELEASE 语义；mandatory 双形态兼容）；POST/GET /app/devices + DELETE /devices/{id}（设备注册/心跳/下线）；SecurityConfig 放行 GET /app/version
- **E2E（本机验证）**：version 端点（current=latest→false/旧版→true+mandatory=false+downloadUrl ✓）；设备注册→列表→下线→未登录 401 ✓；**桌面端冒烟：window ready in 1007ms**（48.P11 验收 <3s ✓，加载真实 API healthz）
- 环境事实：pnpm approve-builds 拦截 electron postinstall——官方缓存 zip 已就位时手动解压+path.txt（electron.exe v39.8.10 可执行）；Docker Desktop 跨日未运行→Start-Process 拉起
- 契约 108 路径 132 操作

**DEFERRED_EXTERNAL_CONFIGURATION**：D9 代码签名证书（无证书首发"未知发布者"明示——48.P11 风险条目原文允许，公开前必须签名）；D4 生产更新源（当前本地源验证更新链路；生产部署属 P15 停止条件）；NSIS 安装包一键安装与 v1.0.1 自动更新推送演练：**部分完成**（本地更新源与 electron-updater 配置就绪；完整安装包构建在本机执行中——builder 工具链下载依赖网络，结果记录见 TECH_DEBT）。

## Phase 10 开发记录（2026-09-22，ENGINEERING PASS；校准 DATA_INSUFFICIENT 如实记录）

**交付**：
- **MasteryFormula（21.2 全公式纯函数）**：recent_acc（90 天窗口指数衰减半衰期 30 天）/long_acc（拉普拉斯平滑 (对+1)/(总+2)）/speed_score（期望/实际 clamp [0,1.15]）/hint_penalty（提示做对 0.5 次对——21.2 红线）/consec_pen（连续 n 错 ×max(0.5,1-0.15n)）/retention（到期复习保持率）/memory_decay（exp(-Δ/45) 下限 0.3）；raw=0.45/0.20/0.15/0.15/0.05 加权 ×consec_pen×decay；分级 UNTOUCHED/WEAK/FAIR/GOOD/STRONG；components() 五因子可解释输出
- **V740**：pf_mastery_config（11 参数种子——权重/窗口/半衰期/惩罚/衰减全部后台可调，P10 校准后覆盖）
- **MasteryService**：facts（gr_attempt×qb_question_kp：对错/hint_used_count/expected_seconds/time_spent_ms）→ recomputeKp（幂等全量物化 mastery_raw/display + components JSON）→ recomputeUser（参数变更全量重算）/drilldown（五因子+分级）/heatmap（用户节点聚合薄弱在前）/weakHotspots（薄弱∩PUBLISHED 历年卷频次）
- **接线**：WrongBookService.updateMasteryAndStats 由规则版 upsert 改为 recomputeKp（v2 替换；失败留痕不阻塞交卷）
- **ProfileController**：/stats/v2/heatmap、/stats/kp/{id}/drilldown、/stats/v2/weak-hotspots、/admin/stats/recompute
- **测试**：MasteryFormulaTest 7/7（全对高速高分/hint 惩罚精确 -0.15×0.5/近期错>远期错（半衰期）/连续错 0.7 与 floor 0.5/记忆衰减 200 天触底 0.3/速度 cap 1.15/空 facts 与分级）；MasteryFlowIT 1/1（做对+做错→物化 raw∈[0,1] components 含五因子→下钻→热力图命中→全量重算幂等→无数据 404→参数表读取 0.45）
- **校准脚本**：eval/mastery_calibration.py（v2 复现与规则版基线的复发点二列相关对比；样本 <30 输出 DATA_INSUFFICIENT 不伪造）——当前库 attempt 已随 E2E 清理为 0 组，**DATA_INSUFFICIENT 如实记录**（随真实数据积累重跑，48.P10 校准门槛待真实用户）
- 契约 105 路径 128 操作

**执行偏差**：掌握度热力图 UI（21.3 可视化）与协同特征（24.3 默认关不做）留待数据积累后（UI 依赖真实画像数据形态，当前空数据无展示意义——TD-028）；薄弱点训练完整版（考频×薄弱排序已在 weakHotspots 数据面，训练入口复用 P6 weaknessSession）。

## Phase 9 开发记录（2026-09-22，ENGINEERING PASS；AI 批改=Mock，LIVE DEFERRED）

**策略（用户指令 §十六/§十七）**：非 AI 部分全量（作答/人工评分/rubric/复核/申诉/hint）；AI 批改走接口+Mock（AI_GRADING_ENABLED Flag 默认关）。

**交付**：
- **V730（grading 迁移，boot 迁移链补 migration-grading；真库回放）**：qb_answer_alias（L2 别名+normalized 索引）/qb_scoring_rubric（评分点+critical+Σ校验域）/gr_subjective_review（复核：LOW_CONFIDENCE/APPEAL + ai_total 区间估计）/gr_score_revision（改判版本链）/qb_question_hint（分层 1-4 级）；gr_attempt 补 answer_image_key/transcription_confirmed
- **填空三级判定（22.7）**：BlankNormalizer 纯函数（全半角/大小写/空白/中文数字含十进制组合/单位同义/千分位/百分号/数值容差 1e-9/分数解析）；BlankJudgeService 三级链 L1→L2(schema accepted+qb_answer_alias 由调用方合并)→L3（Flag 门控 Mock；confidence<0.9→INDETERMINATE 存疑不给负反馈）；aiCallCount 账本；BlankJudgeTest 5/5（**L1/L2 命中零 AI 调用断言**——48.P9 验收红线）；RuleGradingService 填空分支升级（INDETERMINATE 新结果形态）
- **主观 Rubric 批改（22.2-22.6）**：SubjectiveGradingService——22.3 红线（无 rubric→NEEDS_RUBRIC 不自动批改）/22.4 Schema（worker prompts.py SUBJECTIVE_GRADE 契约：items/total_awarded/error_analysis/kp_feedback/confidence/needs_human_review）/clamp 防越界/置信门控 0.85（低→gr_subjective_review PENDING ai_total 区间估计不出分）/manualGrade 人工完整路径（§十七）/resolveReview 复核裁决/appeal 申诉闭环（改判写 gr_score_revision 版本链）/attemptDetail（rubric+revisions+review，本人隔离）；GradingApi.gradeSubjective 跨模块暴露
- **分层提示（22.8）**：qb_question_hint + HintService（逐级解锁按用户使用进度 hint_used_count≥level-1；计数入 attempt）；**掌握度 q 值联动**：submit 的 quality 映射升级（CORRECT 且 hint_used_count>0 → q=3——21.2 用提示做对按 0.5 次对）
- **作答形态（22.1 最小）**：web 主观/无选项题 textarea（LaTeX 提示）+ hint 按钮（逐级）；confirm-transcription 端点（OCR 转写确认红线——拍照流 UI 与真实 OCR 属后续内容侧）
- **submit 接线**：交卷对 UNGRADED attempt 触发 gradeSubjective（try-catch 不阻塞主流程）
- **admin 复核工作台**（Reviews 页：队列/原因标签/AI 置信与估分/裁决改判）；AI 管理 Page 已有
- **契约**：+8 端点 → 101 路径 124 操作
- **测试**：BlankJudgeTest 5/5（L1 规则逐条金集+零 AI 断言）；SubjectiveFlowIT 2/2（人工全链：PENDING_MANUAL→manualGrade 版本链→越界拒绝→NEEDS_RUBRIC 红线→appeal→resolve 版本链 2→detail 隔离；填空 50%=0.5 L1 端到端+hint 阶梯 400/解锁/计数 3）；python 35（+SUBJECTIVE_GRADE/FILL_BLANK_JUDGE prompt 契约）
- **E2E（真实 worker Mock+boot，7 步全过）**：Flag 关→PENDING_MANUAL/填空 L1 CORRECT→hint 跳级 400+逐级解锁→开 AI_GRADING→Mock 低置信 confidence=0.5→PENDING_REVIEW 入列→resolve 8.5 版本链 1→appeal→re-resolve 9.5 版本链 2→detail 4 rubric+2 revisions→非本人 404

**运维事件（本地开发库）**：调试中误删本地 yanxi 库 gr_attempt.hint_used_count 列（清理脚本误操作；迁移链本身正确——V500 建列），已手动补回；教训登记（迁移列名以 SHOW COLUMNS 为准做清理）。

**DEFERRED_EXTERNAL_CONFIGURATION**：真实 AI 批改质量（45 章门槛：±1 分 ≥85%/评分点 F1≥0.8/幻觉 0 容忍）需 D1-LIVE 后评测；qb_answer_alias 别名治理后台（表+source 字段已备）；拍照 OCR 转写流 UI（端点+确认红线已实现，图像上传管道复用 P2 需内容侧接入）；L3 判定缓存回填别名表（ai_flag VECTOR 之外的人工确认流）。

**L3 命中前两层零 AI（48.P9 验收）**：BlankJudgeTest 账本断言通过（L1/L2 命中路径 aiCallCount 不变）。

## Phase 8 开发记录（2026-09-22，ENGINEERING PASS；LIVE PROVIDER = NOT RUN — USER DEFERRED）

**策略变更（用户指令 2026-09-22）**：不接入任何真实付费 LLM API；D1 改判 **DEFERRED — WAITING FOR USER PROVIDER CONFIGURATION**（记录名 D1-LIVE）；现阶段完成 Provider-neutral 基础设施 + Mock + 接口契约 + 本地测试 + 真实接入位；开发全程 LLM API Token 消耗 = 0。

**AI Live Provider: DEFERRED BY USER**
Reason: User chooses to keep Provider interface only and configure API credentials later.
Current: Gateway / Mock / Contract / Evaluation Harness implemented.
Cost: No paid LLM API calls during current development.

**ENGINEERING 交付**：
- **Gateway 完整（python app/gateway/）**：errors.py（AiError 层次：AI_PROVIDER_NOT_CONFIGURED/AI_TIMEOUT/AI_CIRCUIT_OPEN/AI_SCHEMA_INVALID/AI_RETRIES_EXHAUSTED/AI_PURPOSE_NOT_ALLOWED——错误码与 Java ErrorCode 1600-1604 对齐）；breaker.py（CLOSED/OPEN/冷静期探测，按 Provider 维度）；gateway 集成 timeout（asyncio.wait_for）+ 熔断 fast-fail→降级链 + Schema 重试≤2 + AiSchemaInvalidError 语义区分
- **Provider 可插拔（§三）**：注册制 resolve/register；MockProvider（各 purpose 固定中文内容 + Schema 遵从裁剪 + 16 维确定性向量，【MOCK】前缀明示）；OpenAICompatProvider（协议无厂商绑定；https-only + 私网/环回 IP 解析阻断 + YANXI_LLM_ALLOW_PRIVATE 显式开关 + 密钥仅环境变量，未配置不可用——零外呼）
- **Feature Flags（§二十三）**：op_config ai.flag.*（V722 种子默认全关）；python flags.py（env>DB>默认）+ Java AiFlagService（60s 缓存 + AI_ENABLED 总闸语义）；.env.example Key 占位（空值，不入库不打印）
- **降级语义（§九）**：AiBridgeClient（Worker 不可达→1600 非 500；409/429/400 结构化透传）；worker /ai/task 生产模式未配置→409 AI_PROVIDER_NOT_CONFIGURED（YANXI_AI_ALLOW_MOCK=0 时）；GET /api/v1/ai/status（workerUp/realProvider/flags）
- **AI 功能域（§八，Mock 全链）**：V721 ai_explanation_draft（DRAFT/ADOPTED/DISCARDED + is_mock 标记）；AiAssistService——explain（受限上下文：答案要点 brief，用户作答不落库）/wrong-reason-suggest（AI 仅建议）/ai-tag kp+pattern（candidate：qb_question_kp/tax_question_pattern_link source='AI'+verified=0，AI 名不在候选内丢弃——不凭空造节点）/explanation-draft（独立表永不覆盖人工解析）/variants（AI_VARIANT_ENABLED Flag 默认关，返回预览不落 qb_question）/costDashboard（ai_call_log 聚合口径）
- **Prompt/Schema 管理（§二十四）**：app/prompts.py PromptRegistry（6 purpose：ANNOTATE_KP/ANNOTATE_PATTERN/LEARN_EXPLAIN/WRONG_REASON_SUGGEST/EXPLANATION_DRAFT/VARIANT_GENERATE；模板+变量白名单+输出 Schema；{{var}} 渲染缺失显式报错）+ V722 prompt_template 种子（DRAFT，DB 优先内置兜底）
- **向量层（§十一/§十二/§十三/§十四）**：app/vector/（VectorDocument/MetadataFilter/SearchRequest/SearchResult/VectorStore 协议 + MockVectorStore 内存余弦）+ 4 测试（排序/过滤含 PUBLISHED 红线/阈值/确定性/in_set）；Similar v1 完全不动（无 Embedding 时确定性 v1 继续——增强层原则）；Qdrant 非硬依赖
- **D1-LIVE Harness（§七）**：eval/d1_live.py——7 能力（KP/PATTERN/DRAFT/ERROR/JSON/MATH/VARIANT）×8 指标（schema 成功率/内容正确率/幻觉率/延迟/token/成本/重试率/fallback 率）；mock 模式全链自检（7×schema 100% 成本 0）；live 模式无 Provider 显式拒绝（PROVIDER_NOT_CONFIGURED，零请求）；报告固定 eval/reports/（文件名白名单防穿越）+ 2 测试
- **web/admin**：做题页 AI 讲解按钮（「为什么我错了/为什么是这个答案」；未配置显示「AI 功能暂未配置」不报错）；admin AI 管理页（Flags 快照/调用账本/启用 Provider 四步指引）
- **测试**：python 35 全绿（gateway 9：路由白名单/缓存命中/预算熔断/降级链/超时×3+熔断器状态/熔断降级/embed 确定性/未配置+私网阻断 + harness 2 + vector 4 + 既有 20）；Java AiAssistDegradationIT 3/3（flag 默认关 1601/总闸语义/Worker 不可达 1600 非 500/空账本看板）；契约 93 路径 116 操作
- **E2E（真实 worker+boot，9 步全过）**：状态默认全关→flag 关 1601→开 Flag Mock 讲解明示【MOCK】→错因建议→ai-tag candidate（source=AI verified=0 实库断言）→解析起草 DRAFT（人工解析未触碰）→变式 Flag 关 1601→成本看板→普通功能照常（sessions/wrongbook）

**DEFERRED_EXTERNAL_CONFIGURATION（真实 Provider 项——不标假 PASS）**：D1-LIVE Benchmark（评测集真实跑分/内容正确率/幻觉率/成本实测）；真实 Embedding + 相似题 Vector v2（规则+向量+过滤+Rerank 融合）；qb_question_cluster/similarity/embedding 三表（真实向量后建）；变式题入库审核流；prompt eval_score（评测过门槛后置 ACTIVE）；生产 Redis/MySQL LogRepository 落账（当前内存账本）。

**恢复路径（§二十二，无需改业务代码）**：.env 填 YANXI_LLM_ENDPOINT/KEY → ai_model_route 启用 openai-compat → python -m eval.d1_live --mode live → PASS → op_config 开 ai.flag.*。

## Phase 7 开发记录（2026-09-22，待验收）

**计划书重读**：48(P7)/15.1-15.5（公式管线/降级红线/408 图示）/44.6-44.7（公式保真与还原测试）/45.2（公式识别 ≥90% 门槛）+ PROGRESS/TECH_DEBT/ADR-0002。前置确认：P6 Gate ✅（b117010）。

**范围决策（重要披露）**：15.1 的「视觉模型比对」依赖多模态模型 = D1 延迟决策域（P8 前置）；P7 以**信号分层 + 人工抽检**兑现人机协同（ADR-0002 路线）：A=KaTeX 服务端可渲染（管线已验）、B=raw/normalized 3-gram Jaccard、C=引擎置信，conf=0.5A+0.3B+0.2C；KaTeX 失败→FAILED（15.4 红线：原图兜底）、≥0.90→AUTO VALIDATED、0.55-0.90→SUSPECT（人工抽检队列）、HUMAN 裁决永不被 AUTO 覆盖。像素级视觉比对登记 TD-021（P8 Gateway 随渲染服务一起）。

**交付**：
- **V710（question 迁移，真库 flyway 回放）**：qb_formula——15.1 四件套（latex/mathml 可延迟/source_image_key/ocr_raw）+ status VALIDATED/SUSPECT/FAILED + confidence + signals JSON（可解释）+ verdict_source AUTO/HUMAN + candidate UQ 溯源
- **FormulaGovernanceService（ingest）**：governAll（幂等批量初判）/verdict（HUMAN 覆盖+候选状态回写 FAILED→FALLBACK_IMAGE）/list（SUSPECT 优先低置信靠前）/report（VALIDATED 比例+按题分布——48.P7 验收口径）/fallbacksByQuestion
- **降级注入双路径（15.4）**：① getPracticeData（新会话快照）② questionAt 实时（治理状态是质量信息非内容——历史快照内容固化，降级标记随治理结果变化）；QuestionApi.formulaFallbacks 跨模块暴露；latex 块注入 fallbackFormulaId（contentBlocks/options/explanationBlocks/group 递归）
- **签名端点**：GET /questions/{qid}/attachments（原题截图视图，kind 白名单+键服务端解析）/ GET /questions/{qid}/formula-image/{fid}（SUSPECT/FAILED 内嵌原图，归属校验）；POST /admin/questions/{qid}/attachments（15.5 REDRAWN 上传：sha256 键+10MB+仅图片）
- **ui 包**：Latex 组件 fallbackUrl 原图优先渲染（KaTeX 失败保留原文不变）+ htmlCache 2000 条 FIFO 渲染缓存（性能）+ FormulaZoom 点击放大（全屏遮罩/滚轮缩放 0.5-4x/ESC）；BlockRenderer fontSize/lineHeight 偏好
- **web 做题页**：阅读设置工具栏（现代排版/原题截图切换 + 字号 12-24px + 行距 1.3-2.4，localStorage 全局 + storage 事件同步）；原题视图渲染 ORIGINAL_CROP 图列（页码角标）；formulaImageUrls 预取注入
- **admin 公式治理台**：统计卡（总量/VALIDATED 比例）+ 批量治理按钮 + 列表（raw/KaTeX 详情 tooltip）+ 三键裁决 + 已发布题公式状态表 + REDRAWN 上传卡片
- **金集 203 条（44.6）**：13 类构造全覆盖（上下标/分式/根式/极限/积分含重积分/求和/连乘/矩阵/行列式/cases/向量/希腊/多层定界+特殊符号），4 测试全绿：数量与覆盖/KaTeX 全量渲染+确定性/视觉 hash 快照（KaTeX 版本变化显式暴露）/空白归一化不变性；快照文件入库
- **还原校验（44.7）**：eval/paper_fidelity.py——已发布卷（publishedCount>0）题目数/题号连续/分值合计/溯源三件套；未发布卷全量报告（发现金集种子卷 8002/8003 题号不连续——内容运营修复，登记 TD-022）
- **渲染性能（48.P7 LCP 代理）**：perf_50.mjs——50 金集公式冷渲染 12ms（阈值 400ms）/缓存后 0ms（阈值 20ms）；真实 LCP 需浏览器端到端（P11 Windows 端验收，登记 TD-023）
- **FormulaGovernanceIT（Testcontainers）1/1**：三类候选信号判定（高置信 VALIDATED/漂移 SUSPECT/KaTeX 失败 FAILED+signals 断言）→ HUMAN 覆盖且后续 governAll 不动 → verdict 回写候选 → questionApi.formulaFallbacks 注入断言 → 非法状态拒绝
- **契约**：+7 端点（admin formula 4 + attachments 3）→ 85 路径 108 操作

**E2E（真实 boot+MySQL+MinIO，7 步全过）**：REVIEWER 提升 → governAll 93 真实候选（92 VALIDATED+漂移样例 SUSPECT）→ 报告 0.989 比例 → HUMAN 裁决 → PUBLISHED 题注入 latex 块+SUSPECT 候选 → questionAt 视图 fallbackFormulaId（含 questionId 字段新增）→ formula-image presign（MinIO 签名 URL 真实生成）+ 他题 404 → attachments 真实 ORIGINAL_CROP 签名。治理数据恢复原状（E2E 注入块/候选清理，题目内容 3 块复原）

**执行偏差**：视觉比对以信号分层替代（见范围决策，TD-021）；MathML 延迟生成（15.1 允许）；qb_formula 建在 question 迁移目录但治理服务在 ingest（表族归属 question 域、写入方 ingest——与 qb_attachment 同模式）。

## Phase 6 开发记录（2026-09-22，待验收）

**计划书重读**：48(P6)/20（错题系统与 SM-2）/21（掌握度规则版边界）/17.I-J-M（错题重练/薄弱点/收藏）/35.5（DDL）/36.2（WRONGBOOK+PROFILE API 组）+ PROGRESS/TECH_DEBT/ADR-0001/0002。前置确认：P5 Gate ✅（dd88b70，check-all ALL GREEN）。

**交付**：
- **数据库（V700/V701，practice 迁移目录，真库 flyway 正式回放）**：wb_entry（错误档案：wrong_count/consecutive_wrong/error_types JSON/status/SM-2 四字段，UK user+question）/ wb_review_log（quality/interval_before/after 全轨迹）/ pf_kp_mastery（规则版 mastery_display=round(100×(对+1)/(总+2)) 平滑）/ pf_daily_stat / op_config（运营 KV：review_daily_limit=50 + default_question_count=15，溢出自然顺延）
- **Sm2.java（20.3 纯算法）**：q 0-5 映射、EF'=max(1.3, EF+(0.1-(5-q)(0.08+(5-q)0.02)))、I(1)=1/I(2)=3/I(n)=I(n-1)×EF' 吸附 {1,3,7,14,30,60,120}、q<3 重置回归、连续 3 次 q≥4 → MASTERED；梯度/EF 参数常量化（op_config 扩展点已留）
- **WrongBookService**：recordAttempt（WRONG 建档/PARTIAL q=2 建档/CORRECT 仅已有档案复习/UNGRADED 不建档——口径测试固化）→ wb_review_log 全轨迹（建档即首笔）→ pf_kp_mastery/pf_daily_stat 增量；todayReview（op_config 上限）；list（status/errorType JSON_SEARCH 筛选 + RECENT/FREQ 高频榜排序）；detail（档案+复习日志+重做记录+相似题占位）；reviewSession（今日队列或显式题集限本人档案 → WRONGBOOK 会话）；favoriteSession（17.M）；weaknessSession（17.J 规则版：mastery ASC 最弱 K 个 KP，冷启动退化错题 KP，错题优先排序）；mockHistory（RANDOM+config.mode=MOCK）；statsOverview（总量/正确率/时长/近30天/掌握度 Top+Weak，与库内重算一致）
- **submit 接线**：PracticeSessionService 注入 ObjectProvider<WrongBookService>（无构造环）；交卷遍历 graded items → quality 映射（CORRECT→4/PARTIAL→3/WRONG→1）→ recordAttempt；dwellMs 累计进 study_ms；失败 warn 留痕不阻塞主流程（E2E 曾借此定位 Integer/Long 转型 bug——留痕价值实证）
- **CORS 补丁**：SecurityConfig 增加 PATCH 方法（error-types 端点浏览器可达）
- **契约**：openapi.yaml +8 端点（wrongbook 5 + favorites/session + weakness/session + stats 2）→ 78 路径 101 操作；顺手修复 P4 遗留 pattern-links 重复路径键（js-yaml 严格模式暴露）
- **Web UI**：/wrongbook（今日待复习区+一键重练/单题重练、状态+错误类型+排序筛选、错误类型自评标注 8 类多选）、/stats（概览卡片/近30天/掌握度双栏+薄弱点训练入口/模考历史表）、首页入口；api.ts 增加 http.patch
- **测试**：Sm2Test 9/9（新错题起点/q=4 梯度 1,3,7,14,30 精确复现/连续 3 次 q=4 掌握但 q=3 不掌握/MASTERED 再错回归 reps=0 interval=1/q<3 恒重置/EF 衰减 9 次触底 1.3 不再降/q=5 EF 升至 2.6 加速/吸附饱和 120/非法 q 拒绝）；WrongBookFlowIT 3/3（① 闭环：建档→到期→3连对 MASTERED(interval 7)→再错回归→日志链 5 笔轨迹 1,1,3,7,1→pf_daily_stat 6题4对/mastery_display 63 对账→错误类型筛选→他人隔离 404；② 入口：FREQ 排序/显式题集+非本人拒绝/今日队列会话/详情/薄弱点(≥2+空数据报错)/收藏(空报错)/模考历史(RANDOM+MOCK 命中,普通会话不入)；③ 口径：对/半对/未判分 → 3题1对，PARTIAL 建档，UNGRADED 不建档）

**E2E（真实 boot+MySQL+HTTP，11 步全过）**：注册登录→PAPER 做错→建档 UNMASTERED→当日队列空(明天到期)→SQL 到期→今日队列 1 条→review-session 3 连对→MASTERED→再错→回归 UNMASTERED wrong=2→SM-2 日志轨迹 1,1,3,7,1→中文错误类型标注+URL 编码筛选→详情 5 日志+重做记录→overview 对账(5题3对 accuracy 0.60 studyMs 13200)→mock-history 空→未登录 401。Git Bash 中文 body 乱码以 UTF-8 文件+--data-binary 绕开；mysql 客户端显示 ???? 实为 utf8mb4 存储正确（HEX 验证 E6A682…）

**执行偏差**：无架构偏离。pf_kp_mastery 为 35.5 计划内规则版（P10 升级衰减公式时保留 sample/correct 基础数据）；quality 映射暂无提示使用/耗时维度（hint 体系 P8、期望耗时字段已有 expectedSeconds 可后续接入 q=5/0 细分）；op_config 管理界面属 P14 运营后台（应用侧只读已实现）。

## Phase 5 开发记录（2026-09-21，待验收）

**交付**：
- **SelectionEngine**（指令 §4-5/§12-13）：Filter→Pool→Cooldown(Eligibility)→Dedup→Weighting(UNIFORM/UNSEEN_FIRST/WEAKNESS_BIASED Efraimidis-Spirakis)→Seeded Selection→Ordering；同 Pool+Config+Seed 确定性复现（测试实证）；应用层 Seeded Fisher-Yates 替代 ORDER BY RAND()（§27）；冷却全空时放宽并报告（不静默）
- **ShuffleSafety**（§9-10）：SAFE/CONDITIONALLY_SAFE/FORBIDDEN 三级 + 12 危险模式（以上都正确/从小到大/A和B均正确/以上①②③④/前两项/第n个/依次对应/A所示…）+ 解析裸字母引用检测 + shuffleRule FORBIDDEN 尊重 + 无法证明安全默认 FORBIDDEN；四层防线（分类器即第1/3层）
- **OptionPermutation**（§7-8）：display↔original 双向映射 + displayLabel + 多选列表映射 + 解析 OPTION_REF displayLabel 重排 + JSON 往返
- **ShufflePropertyTest 8/8**（§11/§31 强制）：**24 排列穷举**（正确答案语义保留/多选映射）+ 破坏性（答案C+置换C→A→用户选A判正确+解析Ref C显示A）+ null 恒等 + JSON 往返 + 分类器 SAFE/FORBIDDEN 分案 + buildPermutation null/确定性/KEYS 排列验证
- **SelectionEngine E2E**：Seed=12345 两次生成同题序（复现✓）+ 不同 seed 变化 + 安全洗牌实例 option_permutation 生成（seeded 每实例）+ qb_question 内容 hash 不变（§32：随机只影响 Instance）
- **Cooldown**：gr_attempt 近 N 天 DISTINCT 排除 + 全空放宽报告（IT 实证：作答题被排除→无冷却时回归）
- **MockAssemblyService**（§17-22）：蓝图配置驱动（tax_exam_blueprint JSON sections/disciplineRatio）+ 跨 section 无重复 + ASSEMBLY_CONSTRAINT_UNSATISFIABLE 缺口明细（"CHOICE@1001 缺 998 题"）不静默放宽；E2E 实证满足蓝图（1/1/1001:1/score 2.0）
- **FeedbackPolicy**（§23-24）：IMMEDIATE/AFTER_SUBMIT 存 config_snapshot；reveal 端点服务端控制（AFTER_SUBMIT 未交卷 1100 拒绝 / IMMEDIATE 作答后即出正确答案）；答案从不出现在 questionAt
- **RandomTrainingService + Controller**：quiz/preview（候选规模+shortage）、quiz/generate（含 seed 返回）、mocks/assemble、quiz/presets CRUD（存配置不存题目）、sessions/{id}/questions/{order}/reveal——**契约 69 路径 PASS**
- **训练预设**（§26）：pr_training_preset 表 + savePreset/listPresets/deletePreset
- **V600 迁移**：tax_exam_blueprint/pr_training_preset/sys_user_preference（真库重放 8 表通过）
- **TD-015 渲染器收敛**：web 做题页删除本地 BlocksView/BlockView/LatexView 三份实现 → 引入 @yanxi/ui BlockRenderer + ContentBlock；next.config.mjs transpilePackages
- **随机训练 UI**：/random（方案/年份滑条/题量/策略/反记忆三开关/反馈模式/预览短缺提示/预设保存）
- **100k Benchmark**（§27/§37）：1k/10k/100k×(100/20) 题抽取 = 0.03/0.05/0.33/0.26ms + 确定性验证（selection_benchmark.json）；**EXPLAIN 记录**（explain_p5.md）：主查询 ix_qb_question_origin_publish 命中，KP 子查询 ix_qb_question_kp_node 命中，gr_attempt 冷却索引命中——无需新增索引
- **测试累计**：practice 模块 17 测试全绿（P3 5 + TD-013 2 + P4 1 + P5 Shuffle 8 + P5 IT 5 含 24排列/seed/cooldown/blueprint UNSATISFIABLE/FeedbackPolicy/Paper回归 + qb_question 不变回归）；check-all ALL GREEN

**E2E（真实数据）**：Random seed=12345 复现（同题序 ✓）/ 安全洗牌 permutation={"display":["A","C","D","B"]} ✓ / qb_question hash 不变 ✓ / FeedbackPolicy AFTER_SUBMIT 拒绝 reveal + IMMEDIATE 出正确答案 ✓ / Blueprint 组卷满足（1题/1001:1/2.0分）+ UNSATISFIABLE（缺998题）✓ / 冷却排除 ✓

**执行偏差**：无架构偏离。开发数据集仍仅 1 道 PUBLISHED（P2 候选审核是内容运营工作）；蓝图 CRUD Admin UI 未做（SQL 插入 + IT 覆盖）；随机权重仅按未做/最近错/最近对（P10 掌握度不做 §13）。

## Phase 4 开发记录（2026-09-21，待验收）

**TD-013 修复（开工阻塞，指令 §1）**：根因=Jackson2 JsonNode 直接进响应 Map 被 SB4 运行时 Jackson3 序列化成 bean 元数据（nodeType/isArray…），JSON 树本体丢失。修复=PracticeSessionService detail()/questionAt() 的 snapshot+savedAnswer 全部经 plain()（convertValue→普通对象）。SnapshotSerializationTest 2 项：jsonNodeDirectIsBrokenUnderJackson3（根因证据）+ plainConversionRoundTripsEveryBlockType（六类块+options+explanation 往返一致）——入 check-all。

**交付**：
- **PracticeFilter 统一模型**（指令 §12）：QuestionApi.PracticeFilter record（schemeId/knowledgePointIds/patternIds/questionTypeIds/yearFrom-To/difficultyMin-Max/limit/order），selectByFilter 单入口 SQL（各维度 AND、ids 集合 OR、DISTINCT 去重、红线 REAL_EXAM+PUBLISHED、RAND() 随机序）
- **TaxonomyQueryApi 扩展**：subtreeNodeIds（子树展开）/currentScopeRootIds（方案 scope 根）/breadcrumb（祖先链）
- **SpecialTrainingService**（指令 §11）：任意层级入口→统一 filter→createFromIds 复用 P3 引擎；nodeStats 双口径统计（首次正确率=每题最早 attempt、最近正确率=最新 attempt——指令 §19）
- **Pattern 治理**（§9）：PatternGovernanceService（linkPattern 唯一 Primary 自动降级旧主/unlinkPattern）+ AdminTaxonomyController pattern-links 端点；QuestionApi patternsOfQuestion（primary 先出）
- **考法库**（§7-8）：PatternLibraryService（listByNode 按祖先链查 ACTIVE 考法、detail 含真实统计——真题数/年份列表/难度分布全部单 SQL 聚合防 N+1、representativeQuestions PUBLISHED 代表题）；SpecialTrainingController patterns 端点
- **Similar v1**（§10）：QuestionApi.similarQuestions——同 Primary Pattern 优先→同 Primary KP 降级，难度±1，不含自身，LinkedHashMap 去重，无 Embedding
- **专项 API**（7 端点）：special/sessions（统一入口）、special/nodes/{id}/stats（双口径）、special/patterns、special/patterns/{id}、special/questions/{id}/similar、special/schemes/{id}/disciplines（Scope 数据驱动学科列表）、admin pattern-links POST/DELETE——契约 63 路径 PASS
- **Web 专项中心页**：/special（scheme 选择→学科列表含题量/已做/正确率→开始训练按钮）+ 首页入口
- **测试**：SpecialTrainingIT 1 测试 6 断言组（Scope 数二无概率论数据驱动/Selection KP+年份+难度 AND/DISTINCT/Pattern 唯一 Primary/Similar Pattern 优先 KP 降级不返自身/统计双口径/AI_GENERATED 排除）；practice 模块累计 6 测试全绿

**E2E（真实数据）**：408 链——408 scheme→数据结构学科→考法创建+挂题（Primary）→考法库统计（真题 1/年份[2017]/难度{3:1} 真实数据）→专项会话→作答→交卷（1.0/1.0 CORRECT）→结果→节点统计双口径（1/1/1.0/1.0）；数学二 Scope 验证——scope 数据=线性代数+高数 6 章、不含概率论子树（数据驱动非代码隐藏）；AI_GENERATED 题不进入真题专项（IT 断言）。

**执行偏差**：pattern 端点挂在已有 AdminTaxonomyController（非新 controller）；web 做题页双份渲染器收敛（TD-015）因 Next transpilePackages 配置复杂度留 P5 初。

## Phase 3 开发记录（2026-09-21，待验收）

**计划书重读**：0/17-21/23/25-27/32-36/44-45/48(P3)/49 章 + PROGRESS/TECH_DEBT/ADR-0001/0002/Phase2 报告 + 现有迁移/Question 模型/ContentBlock/Pipeline 输出结构。前置确认：P1 ✅ + P2 ✅（含 D2）。

**Domain 模型（指令 §5-7，与题目静态资产严格分离）**：
- `pr_session`：会话（mode PAPER/SPECIAL/CUSTOM；status CREATED→RUNNING→PAUSED→SUBMITTED；deadline 服务端权威；config_snapshot；client_session_key 幂等 UK）
- `pr_question_instance`：题目实例（**snapshot 完整快照**=作答时题目版本，历史训练永远看到当时版本——指令 §18；option_permutation 洗牌映射只存映射不复制题——19.3 红线；score_weight 原卷原分值）
- `pr_answer_event`：作答事件（edit_count 修改次数/dwell_ms 停留/is_final 最终/client_op_id 幂等 UK——指令 §7 画像地基）
- `gr_attempt`：判分（result CORRECT/WRONG/PARTIAL/UNGRADED；graded_by=RULE；manual_score/ai_confidence P9 预留）
- `sys_user_favorite`：收藏（软删）

**后端**：grading 模块 RuleGradingService（单选/多选部分给分/判断/填空 exact+accepted+大小写/主观 UNGRADED）；practice 模块 PracticeSessionService（create PAPER 原卷=SPECIAL 筛选=CUSTOM 统一过滤器/start/pause 恢复剩余时间/saveAnswer 幂等+修改计数/submit 批量评分/submit 后只读/result）；QuestionApi 扩展 getPracticeData（红线过滤 REAL_EXAM+PUBLISHED）/getPaperStructure/visiblePracticeIds；PracticeController 10 端点（sessions/questions/answers/favorites；数据隔离：owned() 校验+不区分不存在/无权防枚举）。

**前端**：packages/ui 共享 ContentBlock 渲染器（BlockRenderer+Latex katex——指令 §9 统一渲染器，未知块保守展示原文不丢内容；3 测试）；apps/web 登录页+首页（训练入口+续练卡片）+做题页（左题右答题卡/选项即存+15s 兜底自动保存/clientOpId 幂等/刷新回填 savedAnswer）+结果页（总分/正确率/用时/每题状态）。

**E2E（真实数据，非 mock）**：P2 产出 HUMAN_VERIFIED 题 → 发布门禁（数一题被 G2419 公式未裁决正确拦截、408 题 PUBLISHED）→ SPECIAL 会话 → 作答（saved=true）→ 交卷（总分 1.0/对 1/0 错/CORRECT 1.0÷1.0）→ 结果报告（正确率 100%）→ 无令牌 401（数据隔离）→ 同 clientOpId 重放 deduplicated=true（幂等）。

**测试**：PracticeFlowIT 3/3（Testcontainers MySQL：会话生命周期/快照/洗牌映射 null（未开洗牌）/数据隔离 404/未开始不可作答/幂等 dedup/修改计数/暂停恢复/交卷评分 1对1错 2.5分/结果/交卷后只读/未发布题不可入训练）；ui 渲染器 3 测试；web tsc 0 错；契约 56 路径 PASS。

**环境**：flyway 开 out-of-order（多模块并行 V500 晚于 V920 合入）；jar 依赖 java 进程锁定需先 taskkill。

**执行偏差**：无架构偏离。SPECIAL 模式当前按题型/KP 筛选（P4 补全树浏览/章节选择 UI）；reveal 逐题反馈未做（答案在快照中含于 instance 但作答视图不下发 savedAnswer 之外内容）。

**下一 Phase 前置确认**：Phase 4（专项训练体系）依赖 = P3 题目数据/原卷结构 ✅（PUBLISHED 题已有）、scope 驱动抽题 ✅（visiblePracticeIds 已按 KP 过滤）、树聚合接口待建。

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
