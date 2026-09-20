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
