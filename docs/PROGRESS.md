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

## Phase 8 开发记录（2026-09-22，部分完成 → 命中停止条件暂停）

**停止原因（用户自动模式指令 §停止条件）**：P8 前置依赖 D1（LLM 厂商与模型路由组合，54 章）——D1 的评测驱动决策需要真实 API 调用（各家结构化输出稳定性/公式理解/价格实测对比）= 外部账号/密钥/付费服务。按指令执行「接口+Mock 后停止」：不购买、不注册、不使用未知密钥。D3（向量库选型）同因阻塞（Embedding 需真实模型）。

**已完成（D1 无关部分，全部零外呼）**：
- **V720（ingest 迁移，真库验证）**：ai_model_route（purpose UQ/provider/model/温度/预算/缓存TTL/降级链）、ai_call_log（OK/CACHE_HIT/SCHEMA_INVALID/PROVIDER_ERROR/FALLBACK 全状态账本 + purpose/user 双索引）、prompt_template（purpose+version UQ，23.5 版本化）
- **Gateway 实现（app/gateway/）**：
  - router.py：RouteDecision + 内存默认路由（8 用途白名单 23.2 全量 MOCK）+ DbRouteRepository（ai_model_route 表读取，缺表回落默认不阻断）
  - providers.py：注册制适配器——MockProvider（确定性输出+JSON Schema 遵从生成器+16 维确定性向量）；OpenAICompatProvider（OpenAI 兼容协议=智谱/通义/DeepSeek/vLLM 通用；**endpoint 仅 https + 私网/环回 IP 解析阻断（SSRF 边界）+ 自托管需显式 YANXI_LLM_ALLOW_PRIVATE=1**；密钥仅环境变量，未配置不可用）
  - gateway.py：DefaultAIModelGateway——路由（白名单外拒绝）→ 预算熔断（BudgetExceeded 日累计 vs daily_budget_cents）→ request_hash 幂等缓存（TTL>0 用途命中直接返回+CACHE_HIT 日志零成本）→ Provider 调用 → 最小 Schema 校验（required/类型/枚举）失败带错误重试 ≤2 → 降级链（fallback_provider → 显式失败不静默）；全部调用落 LogRepository
  - 依赖注入设计：路由/日志/缓存三接口可替换（生产 MySQL/Redis，测试内存）——Gateway 逻辑零外部依赖可测
- **测试 6/6（48.P8 四类行为全覆盖）**：路由白名单与默认/mock Schema 遵从与缓存命中（OK×1+CACHE_HIT×1+TTL=0 不缓存）/预算熔断（BudgetExceeded.budget_cents 断言）/降级链（BrokenProvider 3 次重试→FALLBACK→mock；无 fallback 重试耗尽显式失败）/embed 确定性/OpenAICompat 未配置+非 https 拒绝
- Python 全量 26 测试 + ruff clean

**未开始（全部阻塞于 D1/D3，需用户提供决策与密钥）**：真实厂商适配验证、知识点/考法 AI 初标、相似题 Embedding+聚类（D3）、解析辅助起草、学习解释按钮、错题标签建议、变式题生成（Flag）、成本看板真实数据、评测报告（45 章门槛需真实模型跑评测集）。

**恢复路径**：用户提供 ①厂商选择或自托管 vLLM 端点 ②API key（环境变量注入）→ 改 ai_model_route 表 provider=openai-compat + 真实 model → 跑评测集出 D1 报告（ADR）→ 继续 P8 剩余范围。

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
