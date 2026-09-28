# Release Gap Audit（RP-1 · 2026-09-28）

> 基线：commit `8534ebd`（P0-P16 全工程完成）。本报告只陈述实测事实与差距，不美化。
> 总目标：**把现有工程收敛为可真实测试、真实部署、真实使用的产品。**

## 1. Content（内容库）—— 最大差距

实测（本地 yanxi 库）：

| 指标 | 实测值 | Release 目标 | 差距 |
|---|---|---|---|
| PUBLISHED 真题 | **19** | 408 近 10 年全卷 + 数学三方案各 ≥10 年（数千题量级） | **~99% 缺口** |
| HUMAN_VERIFIED 未发布 | 1 | — | 版权未清权（publishable=false） |
| PARSED 待审核 | 95 | — | 在审核队列可处理（金集卷 2024 三卷 50 题 + 管线产物） |
| RAW | 50 | — | 需走完管线 |
| 卷（真实年份） | 仅 2024 三卷（未验证完）+ 2017 E2E 夹具 | 408 2015-2025 + 数一/二/三 | 缺几乎全部年份 |
| rubric（主观题评分点） | **0** | 重点大题覆盖 | 全缺 |
| 答案别名 | **0** | L2 判定需持续回填 | 全缺（L1/L3 仍可用） |
| hint（分层提示） | **0** | 主观/复杂题 | 全缺 |
| 考法 pattern | 4 条 | 主要章节覆盖 | 极少 |
| 知识点节点 | 221 | 408+数学 | 骨架已有，标注率待报表 |

**结论**：内容是 Release 的第一阻塞项。正规链（Pipeline→QualityGate→Review→HUMAN_VERIFIED→PUBLISHED）P2 已建成且经真实 PDF 验证，但**入库量与人工审核量都未发生**。这正是 RP-4（审核效率工具）+ 人工运营要解决的。

## 2. Security（安全）—— 未做过独立完整审计

- Mimosa 扫描在历次 commit 均运行，但**多次完整审计因 python_ast_unavailable 未完成**（最近三次 commit 均提示）。
- 已知未独立复核的面：IDOR 全量（session/wrongbook/profile/sync/device 跨用户）、Answer Leak（考试中 API 是否可提前取答案/解析/rubric）、Sync device spoof、MinIO presigned/object enumeration、JWT refresh 复用检测实际行为。
- **RP-2 将做一次人工逐面代码审计**并出 `docs/security/RELEASE_SECURITY_AUDIT.md`，CRITICAL/HIGH 修复后才能进 RC。

## 3. Windows（桌面端）—— 工程 OK，真机验收未做

| 项 | 状态 |
|---|---|
| Electron 壳（单实例/托盘/快捷键/sandbox） | ✅ 工程验证（启动 479ms） |
| dir 打包产物 | ✅ 研析.exe 冒烟通过 |
| **NSIS 安装器一键安装** | ❌ NOT TESTED（构建链就绪未出包） |
| **自动更新 v1.0.1 推送演练** | ❌ NOT TESTED（本地源+配置就绪） |
| 高 DPI 125%/150%、深色、长题、公式/图片 | ❌ NOT TESTED |
| 代码签名 | D9 DEFERRED（内部允许 unsigned；公开 Gate 硬项） |

## 4. Android —— 工程/bundle 验证 only

- Metro→Hermes bundle 编译通过；Expo Go 扫码路径文档化。
- **真机 ≥2 型号：0 台已测**（NOT TESTED，不假 PASS）。
- `docs/release/ANDROID_DEVICE_MATRIX.md` 待 RP-3 建立。

## 5. Staging —— 未起过栈

- `docker-compose.prod.yml` 语法验证通过，但**从未 clean deploy 起栈**。
- 未验证：Flyway 全量迁移、各容器 crash recovery、Nginx 反代、真实 PDF 上传→做题→同步全链、log rotation。
- RP-5 在本机以生产等价配置起 Staging（不购买任何资源）。

## 6. Legal / 合规 —— 全 DEFERRED（等用户）

- 隐私政策/用户协议：无文本（不得 AI 生成冒充）。工程入口（页面路由/接口）可先行。
- 账号注销/数据导出：接口未实现（39.7 Release Gate 项）→ RP-6 前补工程侧。
- ICP：D8，随部署地区定。

## 7. 版本信息 —— 缺失

Web/Windows/Android/API 均无统一 Product Version/Build Commit/Build Time/Environment 显示 → RP-6 补。

## 8. 差距 → 工作包映射

| 差距 | 工作包 |
|---|---|
| 安全未独立审计 | RP-2（立即执行） |
| Windows/Android 真机 + E2E 清单 | RP-3 |
| 审核效率 + 覆盖 Dashboard | RP-4 |
| Staging 从未起栈 | RP-5 |
| 版本信息/注销导出/RC 清单 | RP-6 |
| 内容量 | 持续（人工审核为主，工具由 RP-4 支撑） |

## Ready Level 判定（当前）

**ENGINEERING_READY**（P0-P16 工程完成、check-all 全绿）。
升到 STAGING_READY 需：RP-2 安全审计 CRITICAL/HIGH 清零 + RP-5 Staging 验证通过。
