# 研析 YanXi · 技术债登记（计划书 52 章）

> 引入规则：任何债务必须（1）有明确偿还触发条件；（2）登记在案；（3）不触碰红线区
> （洗牌安全、发布过滤、SQL 参数绑定、AI 标识、溯源链）。连续两个 Phase 未处理的
> 非红线债升级为 ADR 决策（偿还或接受为永久设计）。

| # | 描述 | 引入于 | 影响 | 偿还方案 | 触发条件 | 状态 |
|---|---|---|---|---|---|---|
| TD-001（D） | MinIO 镜像使用 `latest` tag | P0 | 镜像漂移风险（仅 dev 环境） | ~~锁定具体 RELEASE tag~~ 已改为 `quay.io/minio/minio:RELEASE.2025-09-07T16-13-09Z.hotfix.7aa24e772`（Docker Hub 已停止分发 MinIO，一并迁移源） | Phase 2（对象存储实质使用）前 | ✅ P0 内偿还 |
| TD-002（C） | TypeScript 未采用 7.x（tsgo 原生移植线） | P0 | 编译速度差异；无功能影响 | 评估 typescript-eslint/Next 对 TS7 支持后整体升级（需 ADR） | typescript-eslint 支持上限放开且 Next 官方兼容 | 未偿还 |
| TD-003（C） | ESLint/Checkstyle 规则集为最小骨架 | P0 | 代码质量约束弱 | 随 Phase 1 代码增长补充规则（如边界层约束、复杂度） | Phase 1 开始时 | 未偿还 |
| TD-004（B） | CI 无法本地验证运行结果（无远程仓库，按用户要求不自动创建） | P0 | 工作流正确性未经真实 Actions 执行 | 仓库推送后首次 PR 全绿验证；本地等价入口 `scripts/check-all.sh` 已覆盖 | 用户创建远程仓库并推送 | 未偿还 |
| TD-005（C） | admin 题目编辑器 v0 为简化实现（复杂内容块/图片元数据编辑、KP 树选择体验） | P1 | 后台录入效率；不影响数据模型正确性 | 随 Phase 3 做题页与 packages/ui 统一升级编辑器 | Phase 3 | 未偿还 |
| TD-006（C） | D2 公式 GT 仅 49 项（45 章设想 200+），且 Σ 求和大区构造未覆盖 | D2 | 公式指标置信区间宽 | Phase 2 采集过程中持续人工扩标（VLM 辅助+多源交叉协议已验证） | Phase 2 结束时 ≥200 | 未偿还 |
| TD-007（C） | 题目边界/分值抽取专项评测未做（45 章 F1≥95% 门槛） | D2 | Phase 2 切分管线缺量化门槛 | 10+ 套整卷边界标注 + 规则评测脚本 | Phase 2 切分模块开发前 | 未偿还 |
| TD-008（C） | 扫描页 GT 不全（2021-408 p2/p3 未转写，VLM 全文转写不稳） | D2 | 扫描层 OCR 无法量化 | 人工转写或双人校对后入 data/gt/text | Phase 2 扫描卷接入前 | 未偿还 |
| TD-009（C） | Paddle Windows GPU 依赖 torch/lib CUDA DLL 注入（Linux 不受影响） | D2 | 开发机部署步骤特殊 | 部署文档记录；生产 Linux 验证 | Phase 2 部署 | 未偿还 |
| TD-010（C） | PP-StructureV3 在部分 408 版面漏整块文本（cs408_2017 p3 题 15-23 无文本块）→ 管线切分漏题转人工 | P2 | 408 部分卷需人工切题补齐 | 双引擎版面交叉（RapidOCR 行密度对照）或按页落 NEEDS_MANUAL 提示；边界 F1 评测（TD-007 结果 boundary_td007.json）持续回归 | 下一批 408 导入前 |
| TD-011（C） | 管线切分的题号连续性校验仅在识别到 section 时生效（408 卷 section 丢失时缺页不报警） | P2 | 漏题可能静默流入审核（当前靠审核台人肉发现） | QUESTION_SPLIT 增加按页块密度/题号断档启发式 → 自动建 QUESTION_SPLIT 人工任务 | Phase 2 增量导入前 |
| TD-012（C） | 选项吸附不足：PP 将“(A)...(B)...”并排文本整块输出，选项未拆分为结构化 options | P2 | 选择题需人工补选项（E2E 已实证 G2408 拦截） | splitter 增加 option 行拆分（A./A．/A） 模式 | Phase 2 增量导入前 |
| TD-013（D） | ~~快照 stemText/options 客户端读取为空~~ **已修复（2026-09-21）**：根因=Jackson2 JsonNode 直接进响应 Map 被 SB4 的 Jackson3 序列化成 bean 元数据（nodeType/isArray…），JSON 树本体丢失；修复=PracticeSessionService.detail()/questionAt() 的 snapshot 与 savedAnswer 全部经 plain()（convertValue→普通对象）；SnapshotSerializationTest 2 项（复现+六类块/options/explanation 往返验证）入 check-all | P3→P4 | 已消除 | — | ✅ P4 开工前偿还 |
| TD-014（C） | ~~SPECIAL 仅题型/KP~~ P4 已升级为完整 PracticeFilter（schemeId/KP 子树/pattern/题型/年份/难度/count/order）+ SpecialTrainingService 统一入口 + 专项中心页；逐题 reveal 反馈仍留 P5（答案不下发已保证） | P3→P4 | 收窄为 reveal 项 | P5 | 部分偿还 |
| TD-015（D） | ~~做题页双份渲染器~~ **P5 已收敛**：web 做题页删除本地三份实现，全面接入 @yanxi/ui BlockRenderer（transpilePackages 配置）；一个权威渲染器 | P3→P5 | 已消除 | — | ✅ P5 偿还 |

| TD-016（A） | 开发数据集仅 1 道 PUBLISHED（P2 75 候选待人工审核批量发布——内容运营）；蓝图 Admin CRUD UI 未做（SQL 插入+IT 覆盖） | P5 | E2E 数据规模受限；蓝图操作门槛 | 候选批量审核（正规链）+ Admin 蓝图管理页 | Phase 6 前 |
| TD-017（C） | 随机权重仅未做/最近错/最近对三态（§13 简单版）；分层偏好（KP 均匀覆盖）未实现 | P5 | 权重粒度 | P10 掌握度模型接入后升级 | P10 |
| TD-018（C） | P6 quality 映射为三态（CORRECT→4/PARTIAL→3/WRONG→1），20.3 的 q=5（独立做对且耗时<期望×0.8）/q=0（连错≥2 已在 upsertWrong 强制）/q=2（看解析自评懂了）细分未接 | P6 | 复习调度精度（高/Q 低/Q 未区分；连错强制 0 已实现） | expectedSeconds 已在 qb_question（快照携带）——按 dwellMs 与期望比决定 4/5；"看解析懂了"自评入口随 P8 学习解释接 | P8 | 未偿还 |
| TD-019（B） | SM-2 梯度/EF/阈值常量在 Sm2.java（20.3 要求"系统配置后台可调"）；op_config 表已建仅用于每日上限/默认题数 | P6 | 参数调优需发版 | Sm2 参数从 op_config 读取（启动缓存+刷新钩子）+ P14 运营后台编辑页 | P10 校准前 | 未偿还 |
| TD-020（C） | 错题重练会话为 WRONGBOOK/FAVORITE/WEAKNESS 三 mode 值入 pr_session.mode（计划书 mode 枚举未列）；模考历史用 config_snapshot $.mode=MOCK 判别 | P6 | mode 语义分散（列+config 双处） | 统一 mode 目录常量类 + 文档化（或 mode 细化迁移） | P10/P14 报表前 | 未偿还 |
| TD-021（B） | 公式视觉比对为信号分层（KaTeX 可渲染+raw/normalized 相似+引擎置信），15.1 的多模态模型比对未实现 | P7 | VALIDATED 判定置信弱于视觉比对（当前 AUTO 阈值 0.90 收紧 + SUSPECT 人工兜底） | P8 Gateway 接多模态模型（D1 决策后）+ KaTeX 渲染位图化（headless）做像素级 SSIM；qb_formula.signals 已留扩展位 | P8 D1 后 | 未偿还 |
| TD-022（A） | 金集种子卷题号不连续（8002/8003，44.7 校验发现：sort_order 缺号）；P2 候选批量审核（TD-016 关联）未推进——内容运营线 | P7 | 未发布卷不影响用户，但数据质量债 | 种子 SQL 修正迁移 + 候选批量审核 | P8 前内容运营窗口 | 未偿还 |
| TD-023（B） | LCP 为代理指标（node 侧 50 公式渲染 12ms），真实浏览器 LCP<1.5s 未端到端验证 | P7 | 验收口径弱于计划书 | P11 Windows 端（WebView2/浏览器）lighthouse 实测 | P11 | 未偿还 |
| TD-024（B） | D1-LIVE DEFERRED BY USER：真实 LLM Provider Benchmark/Embedding/成本实测未执行（全程 Mock，API 成本 0） | P8 | AI 内容质量未经真实模型验证；ai_call_log 内存账本未落 DB | 用户配置 YANXI_LLM_* 后：python -m eval.d1_live --mode live → 评测归档 → ADR → 开 ai.flag.*；LogRepository 换 MySQL 实现 | 用户主动配置 Provider 时 | DEFERRED_EXTERNAL_CONFIGURATION |
| TD-025（C） | 变式题生成仅预览形态（返回结果不落 qb_question）；ai_explanation_draft 的 ADOPTED→题目采纳流未接 revision | P8 | Mock 阶段无真实内容可采纳 | 变式题入库（origin=AI_VARIANT DRAFT）+ 草稿采纳走 qb_question_revision 审核流 | D1-LIVE 后内容侧完善 | 未偿还 |
| TD-026（B） | P9 AI 批改为 Mock（低置信路径已通）；真实批改质量评测（45 章门槛）与 L3 缓存回填别名表未执行 | P9 | 批改质量未经真实模型验证 | D1-LIVE 后：评测集 100+ 份双评答案 → ai-grade 真实跑 → 评测归档；L3 判定入 qb_answer_alias（source=AI_CACHE 人工确认） | D1-LIVE 后 | DEFERRED_EXTERNAL_CONFIGURATION |
| TD-027（C） | 拍照 OCR 转写流 UI 与图像上传管道未接（端点/确认红线/存储字段已备）；别名治理后台未做 | P9 | 主观题仅文字作答 | 复用 P2 管线上传 + worker OCR 端点 + web 确认 UI；admin 别名 CRUD | P10 内容运营窗口 | 未偿还 |
| TD-028（C） | 掌握度热力图/下钻 UI 未做（API 已就绪）；校准相关性验证 DATA_INSUFFICIENT（attempt 数据 0 组） | P10 | 校准结论缺真实数据支撑（公式参数仍为默认值） | 真实用户数据 ≥30 user×KP 后重跑 mastery_calibration.py；相关性 v2≥基线则固化参数进 pf_mastery_config；UI 随 P11 端一起 | 有真实数据时 | 未偿还 |
| TD-029（B） | D9 签名证书 DEFERRED（无证书首发"未知发布者"——48.P11 风险条目允许，公开前必须签名）；完整 NSIS 安装器 + v1.0.1 自动更新推送演练未做（--dir 产物与更新链路组件已验证） | P11 | 公开分发不可；更新闭环未端到端演练 | 用户购买证书（停止条件：不自动花钱）→ electron-builder win sign 配置；两次 NSIS 构建（1.0.0/1.0.1）+ dev-update-server + op_app_release 登记 → 桌面端实测更新 | 用户配置签名时 / 公开前 | DEFERRED_EXTERNAL_CONFIGURATION |
| TD-030（C） | 桌面端渲染层加载 Web URL（在线模式）——Web 静态资产未打包进 asar；崩溃上报未接（D6 DEFERRED） | P11 | 离线不可用（P13 范围）；崩溃无遥测 | P13 离线题包 + next 静态导出打包；D6 选型后接 Sentry/GlitchTip | P13 / D6 | 未偿还 |
| TD-031（B） | P12 真机验收（≥2 型号核心旅程）与 APK/EAS 分发未执行——本机无 Android 真机与 SDK（preflight 全红）；模拟器不满足"真机"语义且 SDK 下载 ~3GB 投入大 | P12 | 移动端验收缺真机证据（代码经 Metro/Hermes bundle 编译验证 + Expo Go 扫码即用） | 用户手机装 Expo Go 扫码跑核心旅程（≥2 型号）记录；或安装 Android SDK 后模拟器冒烟 + 真机补验；APK 构建需 SDK/Gradle（EAS 云构建属外部服务另决策） | 用户验证时 | DEFERRED_ENVIRONMENT |
| TD-032（C） | 移动端公式渲染为 LaTeX 源码文本（保真但非排版）；拍照答题流未做（真机相机依赖）；专项/随机/模考移动入口未做（原卷模式已通） | P12 | 数学体验与功能覆盖弱于 Web | KaTeX WebView 复用 Web 渲染；相机流 expo-image-picker + P9 转写确认 API 已备 | P13 移动完善 | 未偿还 |
| TD-033（C） | P13 客户端侧未实现：三端 outbox（持久化+指数退避）、离线本地判分（L1/L2 客户端嵌入）、断网 2h E2E、PWA 缓存 | P13 | 服务端协议全量且 E2E 过；客户端离线能力缺位（当前移动/桌面为在线模式） | Web PWA service worker + 移动端本地库（AsyncStorage/SQLite）+ outbox 重放 sync/push；断网 E2E 浏览器 DevTools offline | P14 窗口或用户要求时 | 未偿还 |
| TD-034（B） | 研析自带 React Admin 为产品域内部内容工作台（仅 B 机 localhost/白名单，不占生态域名）——生态铁律「统一进 DigitalScope Admin」的**登记过渡态** | 生态接入（ADR-029 §5） | 管理入口暂在产品自身而非生态统一后台 | 实际运营需要时按 intelligence 代理模式接入：api-server `modules/yanxi/` X-Service-Token 代理 + admin-web ProductDefinition（`yanxi.operate`）+ 审计桥 | 运营需要触发 | 未偿还（有意推迟） |
| TD-035（C） | Paddle 运行时改为 cpu/gpu 双可选组后，`docs/ops/生产部署清单.md` §2 的 worker 构建示例仍是旧单口味命令（上下文/参数与 staging-up.sh 不一致的历史问题） | 生态接入（ADR-029 §7） | 照抄旧命令会构建失败或装错口味 | 以本文件附录「生态接入部署」为准；后续整份清单统一修订 | 下次部署文档整备 | 未偿还 |
