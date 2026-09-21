# 研析 YanXi · 技术债登记（计划书 52 章）

> 引入规则：任何债务必须（1）有明确偿还触发条件；（2）登记在案；（3）不触碰红线区
> （洗牌安全、发布过滤、SQL 参数绑定、AI 标识、溯源链）。连续两个 Phase 未处理的
> 非红线债升级为 ADR 决策（偿还或接受为永久设计）。

| # | 描述 | 引入于 | 影响 | 偿还方案 | 触发条件 | 状态 |
|---|---|---|---|---|---|---|
| TD-001 | MinIO 镜像使用 `latest` tag | P0 | 镜像漂移风险（仅 dev 环境） | ~~锁定具体 RELEASE tag~~ 已改为 `quay.io/minio/minio:RELEASE.2025-09-07T16-13-09Z.hotfix.7aa24e772`（Docker Hub 已停止分发 MinIO，一并迁移源） | Phase 2（对象存储实质使用）前 | ✅ P0 内偿还 |
| TD-002 | TypeScript 未采用 7.x（tsgo 原生移植线） | P0 | 编译速度差异；无功能影响 | 评估 typescript-eslint/Next 对 TS7 支持后整体升级（需 ADR） | typescript-eslint 支持上限放开且 Next 官方兼容 | 未偿还 |
| TD-003 | ESLint/Checkstyle 规则集为最小骨架 | P0 | 代码质量约束弱 | 随 Phase 1 代码增长补充规则（如边界层约束、复杂度） | Phase 1 开始时 | 未偿还 |
| TD-004 | CI 无法本地验证运行结果（无远程仓库，按用户要求不自动创建） | P0 | 工作流正确性未经真实 Actions 执行 | 仓库推送后首次 PR 全绿验证；本地等价入口 `scripts/check-all.sh` 已覆盖 | 用户创建远程仓库并推送 | 未偿还 |
| TD-005 | admin 题目编辑器 v0 为简化实现（复杂内容块/图片元数据编辑、KP 树选择体验） | P1 | 后台录入效率；不影响数据模型正确性 | 随 Phase 3 做题页与 packages/ui 统一升级编辑器 | Phase 3 | 未偿还 |
| TD-006 | D2 公式 GT 仅 49 项（45 章设想 200+），且 Σ 求和大区构造未覆盖 | D2 | 公式指标置信区间宽 | Phase 2 采集过程中持续人工扩标（VLM 辅助+多源交叉协议已验证） | Phase 2 结束时 ≥200 | 未偿还 |
| TD-007 | 题目边界/分值抽取专项评测未做（45 章 F1≥95% 门槛） | D2 | Phase 2 切分管线缺量化门槛 | 10+ 套整卷边界标注 + 规则评测脚本 | Phase 2 切分模块开发前 | 未偿还 |
| TD-008 | 扫描页 GT 不全（2021-408 p2/p3 未转写，VLM 全文转写不稳） | D2 | 扫描层 OCR 无法量化 | 人工转写或双人校对后入 data/gt/text | Phase 2 扫描卷接入前 | 未偿还 |
| TD-009 | Paddle Windows GPU 依赖 torch/lib CUDA DLL 注入（Linux 不受影响） | D2 | 开发机部署步骤特殊 | 部署文档记录；生产 Linux 验证 | Phase 2 部署 | 未偿还 |
| TD-010 | PP-StructureV3 在部分 408 版面漏整块文本（cs408_2017 p3 题 15-23 无文本块）→ 管线切分漏题转人工 | P2 | 408 部分卷需人工切题补齐 | 双引擎版面交叉（RapidOCR 行密度对照）或按页落 NEEDS_MANUAL 提示；边界 F1 评测（TD-007 结果 boundary_td007.json）持续回归 | 下一批 408 导入前 |
| TD-011 | 管线切分的题号连续性校验仅在识别到 section 时生效（408 卷 section 丢失时缺页不报警） | P2 | 漏题可能静默流入审核（当前靠审核台人肉发现） | QUESTION_SPLIT 增加按页块密度/题号断档启发式 → 自动建 QUESTION_SPLIT 人工任务 | Phase 2 增量导入前 |
| TD-012 | 选项吸附不足：PP 将“(A)...(B)...”并排文本整块输出，选项未拆分为结构化 options | P2 | 选择题需人工补选项（E2E 已实证 G2408 拦截） | splitter 增加 option 行拆分（A./A．/A） 模式 | Phase 2 增量导入前 |
| TD-013 | E2E 显示 PUBLISHED 题快照 stemText/options 在部分客户端读取为空（DB 数据完好、判分链路正确）——getPracticeData 的 Jackson2 JsonNode→plain 转换在部分字段上可疑 | P3 | 仅影响前端展示调试；判分/评分正确 | 复现并修复 QuestionApiImpl.plain() 转换；补快照字段完整性断言测试 | P4 开始前 |
| TD-014 | SPECIAL 模式筛选仅按题型/KP（章节树浏览/分科 UI 留 P4）；reveal 逐题反馈未做（答案在作答视图不下发已保证） | P3 | 功能范围 | P4 随专项训练体系补全 | P4 |
| TD-015 | 做题页 BlockRenderer 与 packages/ui 渲染器为两份实现（web 端未接共享包——CSR 动态 import katex 差异） | P3 | 双份维护 | web 迁移到 @yanxi/ui（需 Next transpilePackages 配置） | P4 |
