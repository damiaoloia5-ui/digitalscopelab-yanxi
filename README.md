# 研析 YanXi

> **考研真题智能训练平台**
> 以真实历年真题为核心资产 —— 采集、加工、组卷、作答、批改、复盘，一条完整的学习闭环。

[![Java](https://img.shields.io/badge/Java-21-orange)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1.1-6db33f)](https://spring.io/)
[![Next.js](https://img.shields.io/badge/Next.js-16-000000)](https://nextjs.org/)
[![Python](https://img.shields.io/badge/Python-3.12-3776ab)](https://www.python.org/)
[![pnpm](https://img.shields.io/badge/pnpm-11-f69220)](https://pnpm.io/)

## 项目简介

**研析 YanXi** 是一个面向考研学生的智能刷题与训练平台。项目坚持一个核心原则：**以真实历年真题作为核心资产**，在此基础上构建采集、质检、题库、训练、组卷、反馈与复盘的完整学习闭环。

平台采用 **API 优先（API-first）** 的多端架构，使用 pnpm monorepo + Maven 多模块 monolith + Python AI Worker 组织：

- **服务端**：Java 21 + Spring Boot 4.1.1 + MyBatis-Plus + Flyway 的模块化单体
- **AI Worker**：Python 3.12 + FastAPI，负责 OCR / 公式识别 / AI 能力
- **Web 端**：Next.js 用户端 + React/Vite 管理后台
- **多端规划**：Electron 桌面端与 Expo/React Native 移动端
- **基础设施**：Docker Compose 编排 MySQL 8.4 / Redis 7.4 / MinIO

项目执行严格的分阶段质量门禁（每个 Phase 均有 DoD 与验收记录），所有架构决策以 ADR 形式沉淀，接口契约以 OpenAPI 先行定义。

## 核心特性

### 真题采集与质量门禁

- 真实真题 E2E 链路：`Source → Asset → Pipeline（12 阶段）→ 候选题 → 人工审核 → HUMAN_VERIFIED`
- 采集流水线覆盖 OCR、版面分析、公式识别、结构化与审核
- OCR / 公式选型 Gate 基于 32 页真题、465 个公式区域 GT 对三类引擎实测对比
  - 确定 **PaddleOCR + RapidOCR 交叉校验 + 原图兜底** 路线
  - 完整评测报告与 benchmark 自测记录

### 训练核心（Practice Domain）

- 账号与考试体系、核心数据模型
- 登录 → 建会话 → 作答 → 交卷 → 评分 → 结果的全链路
- 幂等去重、隔离鉴权等服务端保障
- **专项训练体系**：统一练习过滤模型、考法库与 Similar 相似题推荐
- 学科 Scope 数据化：例如数学二自动排除概率论，并由测试断言保证

### 随机训练 · 反记忆 · 组卷

- **SelectionEngine**：基于种子的确定性选题，支持冷却与加权策略
- **ShuffleSafety**：三级分类与 24 种排列属性测试，保障选项打乱的安全性
- **Blueprint 组卷**：按蓝图自动组卷，识别不可满足约束（UNSATISFIABLE）
- **RevealPolicy**：由服务端统一控制答案与解析的揭示时机
- 渲染器收敛与反馈策略统一
- 性能：10 万级数据量下基准耗时约 0.33ms

### 题库与内容保真

- 公式与复杂内容高保真渲染（规划中）
- 主观题与填空完整批改（规划中）
- 错题系统与学习记录（规划中）

### 工程质量

- 文档驱动开发：总体规划、技术债台账、ADR、运维 SOP 与演练记录
- `check-all` 全链路质量门禁：Java 测试 + 前端测试 + Python 测试
- Testcontainers 集成测试
- OpenAPI 契约先行

## 技术栈

| 层级 | 选型 |
|---|---|
| 服务端 | Java 21、Spring Boot 4.1.1、MyBatis-Plus 3.5.17、Flyway |
| AI Worker | Python 3.12、FastAPI、uv |
| Web 用户端 | Next.js 16、TypeScript 5.9 |
| 管理后台 | React + Vite |
| 桌面端 | Electron（Phase 11 规划） |
| 移动端 | Expo / React Native（Phase 12 规划） |
| 数据库 | MySQL 8.4 |
| 缓存 / 对象存储 | Redis 7.4、MinIO |
| 测试 | JUnit、Testcontainers 1.21.4、Vitest 等 |
| 包管理 | pnpm 11（Node.js ≥ 20） |
| 容器 | Docker Compose |

## 仓库结构

```text
.
├── apps/
│   ├── web/                   # Next.js 用户端
│   ├── admin/                 # React + Vite 管理后台
│   ├── desktop/               # Electron 桌面端（Phase 11 规划）
│   └── mobile/                # Expo / React Native 移动端（Phase 12 规划）
├── packages/
│   ├── tokens/                # 设计令牌
│   ├── types/                 # 共享类型
│   ├── api-client/            # API 客户端
│   ├── domain/                # 领域模型
│   ├── practice-engine/       # 前端练习引擎
│   ├── ui/                    # Web UI 组件
│   └── ui-mobile/             # 移动端 UI 组件
├── services/
│   ├── api/                   # Java 21 + Spring Boot 模块化单体
│   └── ai-worker/             # Python 3.12 + FastAPI
├── infra/
│   └── docker/                # MySQL / Redis / MinIO 编排
├── docs/
│   ├── PROJECT_MASTER_PLAN.md # 项目总体规划与开发计划书
│   ├── PROGRESS.md            # 开发进度记录
│   ├── TECH_DEBT.md           # 技术债台账
│   ├── adr/                   # 架构决策记录
│   ├── api/openapi.yaml       # API 契约
│   ├── design/                # 设计文档
│   ├── evaluation/            # 评测报告
│   └── ops/                   # 运维 SOP 与演练记录
├── scripts/
├── .github/
└── package.json
```

## 快速开始

> 环境要求：Node.js ≥ 20、pnpm 11、Java 21、Python 3.12（uv）、Docker。

```bash
# 1. 安装前端依赖
pnpm install

# 2. 环境自检（工具链、版本、依赖）
pnpm doctor

# 3. 配置环境变量
cp .env.example .env

# 4. 启动本地基础设施（MySQL / Redis / MinIO）
pnpm dev:up

# 5. 启动后端与 AI Worker（见各服务说明与 scripts）
#    services/api 使用 Maven 启动 Spring Boot
#    services/ai-worker 使用 uv 安装依赖并启动 FastAPI

# 6. 全链路检查
pnpm check:all

# 7. 停止基础设施
pnpm dev:down
```

### 常用脚本一览

| 脚本 | 作用 |
|---|---|
| `pnpm doctor` | 环境自检 |
| `pnpm check:all` | 全链路质量门禁 |
| `pnpm dev:up` / `dev:down` | 启动 / 停止本地 Docker 基础设施 |
| `pnpm lint` / `format` | 代码规范与格式化 |
| `pnpm typecheck` | 全 workspace 类型检查 |
| `pnpm test` | 全 workspace 测试 |
| `pnpm build` | 全 workspace 构建 |

## 开发进度

进度以 [`docs/PROGRESS.md`](docs/PROGRESS.md) 为准（截至最近一次更新）：

| 阶段 | 内容 | 状态 |
|---|---|---|
| — | 规划阶段（计划书 v1.0） | 已完成 |
| 0 | 工程地基与规范落地 | 已验收 |
| 1 | 账号 + 考试体系 + 核心数据模型 | 开发完成（待验收） |
| D2 | OCR / 版面 / 公式选型 Gate | 已完成（PASS · 有条件） |
| 2 | 采集流水线 v1 + 审核质量门禁 | 开发完成（收尾验证中） |
| 3 | 训练核心引擎（Practice Domain） | 开发完成（收尾验证中） |
| 4 | 专项训练体系 | 开发完成（收尾中） |
| 5 | 随机训练 + 反记忆 + 组卷 | 开发完成（收尾中） |
| 6 | 错题系统 + 学习记录基础 | 未开始 |
| 7 | 公式与复杂内容高保真 | 未开始 |
| 8 | AI 能力接入 | 未开始 |
| 9 | 主观题与填空完整批改 | 未开始 |
| 10 | 学习画像与推荐完整版 | 未开始 |
| 11 | Windows 桌面端 | 未开始 |
| 12 | Android 端 | 未开始 |
| 13 | 离线与跨端同步 | 未开始 |
| 14 | 运营后台强化 | 未开始 |
| 15 | 生产部署 / 安全 / 监控 / 备份 | 未开始 |
| 16 | Release Gate | 未开始 |

> 项目处于积极开发阶段，尚未达到生产发布状态。各阶段详情、验收记录与技术债见 `docs/`。

## 文档导航

- [`docs/START_HERE.md`](docs/START_HERE.md) — 新人入口
- [`docs/PROJECT_MASTER_PLAN.md`](docs/PROJECT_MASTER_PLAN.md) — 总体规划与开发计划书
- [`docs/PROGRESS.md`](docs/PROGRESS.md) — 开发进度记录
- [`docs/TECH_DEBT.md`](docs/TECH_DEBT.md) — 技术债台账
- [`docs/adr/`](docs/adr/) — 架构决策记录
- [`docs/design/`](docs/design/) — 设计文档（如大题练习三层设计）
- [`docs/evaluation/`](docs/evaluation/) — 选型评测报告
- [`docs/ops/`](docs/ops/) — 运维 SOP、演练日志与内容导入指南
- `docs/api/openapi.yaml` — API 契约

## 架构原则

1. **真题为核心资产**：一切能力围绕真实历年真题组织。
2. **API 优先**：接口契约先行，多端围绕同一契约协作。
3. **模块化单体优先**：服务端在明确模块边界下保持单进程部署，避免过早拆分。
4. **质量门禁驱动**：每个阶段有明确 DoD 与可验证验收记录。
5. **决策留痕**：关键技术选择以 ADR 记录并保留实证。
6. **文档与代码同步**：进度、技术债、契约随代码同步更新。

## DigitalScopeLab 生态

| 仓库 | 角色 |
|---|---|
| [digitalscopelab-main](https://github.com/damiaoloia5-ui/digitalscopelab-main) | 品牌官网 |
| [digitalscopelab-admin](https://github.com/damiaoloia5-ui/digitalscopelab-admin) | 管理后台 |
| [digitalscopelab-api](https://github.com/damiaoloia5-ui/digitalscopelab-api) | 统一后端 |
| [digitalscopelab-diagram](https://github.com/damiaoloia5-ui/digitalscopelab-diagram) | 在线绘图 |
| [digitalscopelab-blog](https://github.com/damiaoloia5-ui/digitalscopelab-blog) | 博客系统 |
| [digitalscopelab-intelligence](https://github.com/damiaoloia5-ui/digitalscopelab-intelligence) | 情报平台 |
| [digitalscopelab-open](https://github.com/damiaoloia5-ui/digitalscopelab-open) | 开源中心 |
| [digitalscopelab-tools](https://github.com/damiaoloia5-ui/digitalscopelab-tools) | 开发者工具箱 |
| [digitalscopelab-yanxi](https://github.com/damiaoloia5-ui/digitalscopelab-yanxi) | 研析考研平台（本仓库） |
| [ambient-translate](https://github.com/damiaoloia5-ui/ambient-translate) | 语境翻译 |
| [InkRealm](https://github.com/damiaoloia5-ui/InkRealm) | 墨境小说创作台 |

## 项目状态

- 当前版本：`v0.1.0`
- 维护状态：活跃开发中（未达生产发布状态）
- 许可证：未提供开源许可证文件，保留所有权利。

## 贡献与反馈

欢迎通过 Issue 提出建议或报告问题；PR 请遵循 `docs/` 中的规范并确保 `pnpm check:all` 通过。

---

© DigitalScopeLab. All rights reserved.
