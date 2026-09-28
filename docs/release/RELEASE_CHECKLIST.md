# Release Checklist（RP-6 · 最终发布门禁）

> 状态值：✅ PASS（有证据）｜⚠️ PARTIAL｜❌ NOT TESTED / 缺失｜🔒 DEFERRED_EXTERNAL（需用户资源/决策）
> Ready Level 见文末（ENGINEERING_READY / STAGING_READY / RELEASE_CANDIDATE / PUBLIC_RELEASE_READY）。

## Engineering

| 项 | 状态 | 证据 |
|---|---|---|
| P0-P16 全部工程 | ✅ | 16 个 Phase PROGRESS 记录 + 每 Phase check-all |
| Migration 可重放 | ✅ | Flyway 22 条（staging 空库 clean deploy 全量通过） |
| OpenAPI 契约 | ✅ | 123 路径 / 148 操作，js-yaml 校验无重复 |
| Tests | ✅ | Java 156+（含 Testcontainers IT）+ Python 35 + 前端 7；check-all ALL GREEN |
| E2E | ✅ API 层 | RELEASE_E2E_CHECKLIST §1-5 + 6.1-6.3 全 PASS |

## Content（第一阻塞项）

| 项 | 状态 | 备注 |
|---|---|---|
| 408 近 10 年原卷 | ❌ | 当前 PUBLISHED 仅 19 题（金集 2024 三卷 50 题 RAW 待审核） |
| 数学方案 | ❌ | 金集卷未过审 |
| 公式治理/答案冲突清零 | ⚠️ | 链路完备；批量裁决随内容批次（RP-4 工具已就绪） |
| 来源发布权限（publishable） | ❌ | 版权清权=用户决策（TD-016 A 类） |
| 覆盖 Dashboard | ✅ | /admin/content/coverage（年份✅⚠❌ 真实口径） |

## Security

| 项 | 状态 | 证据 |
|---|---|---|
| 独立审计 | ✅ | RELEASE_SECURITY_AUDIT：HIGH×1+MED×3 修复+回归；Mimosa 持续扫描 |
| CRITICAL/HIGH 未修数 | ✅ 0 | 全修 |
| 完整 Mimosa 扫描 | ⚠️ | 多次 python_ast_unavailable——人工审计替代；建议用户择机重跑 |

## Windows

| 项 | 状态 |
|---|---|
| 壳工程+冒烟 | ✅（479ms） |
| NSIS 安装/自动更新/托盘/DPI | ❌ NOT TESTED（WINDOWS_TEST_CHECKLIST 待真机批次） |
| 代码签名 | 🔒 D9（公开前必须——用户购买） |

## Android

| 项 | 状态 |
|---|---|
| 工程bundle | ✅ |
| 真机 ≥2 型号 | ❌ NOT TESTED（ANDROID_DEVICE_MATRIX 待设备） |
| APK/OTA 分发 | 🔒（SDK/EAS——外部资源） |

## Server

| 项 | 状态 | 证据 |
|---|---|---|
| Staging clean deploy/重启恢复/备份恢复 | ✅ | STAGING_REPORT（RTO=3s 对账一致） |
| 监控告警 | ⚠️ | healthcheck.sh 最小通道；Prometheus/Grafana 🔒 用户部署 |
| 压测/三天稳定 | 🔒 | 需生产规格资源 |
| Runbook/SOP/DRILL_LOG | ✅ | docs/ops/ 三件套 |

## Legal

| 项 | 状态 |
|---|---|
| 注销/导出接口 | ✅ | /account/export + /account/deactivate（脱敏保留） |
| 隐私政策/协议页面入口 | ✅ 工程入口 | /legal（文本 🔒 用户法务——不 AI 生成冒充） |
| ICP/监管 | 🔒 D8 | 随部署地区 |

## AI

| 项 | 状态 |
|---|---|
| 全 Flag 关闭（无 AI 可 RC） | ✅ | staging 验证 AI_ENABLED=false |
| D1-LIVE 解锁链 | ✅ 就绪 | env→route→benchmark→flag（SOP §8） |

## 版本信息

| 项 | 状态 |
|---|---|
| API /version（Product/Commit/Build/Env） | ✅ | staging-up.sh --build 注入 |
| Web 页脚 / Windows IPC / Android 我的页 | ✅ | 三端读同一 /version |

## Ready Level 判定（当前）

**STAGING_READY** ✅（工程+Staging+安全修复全过）

升 RELEASE_CANDIDATE 还需：
1. ❌ 内容批量审核推进（至少 408 一科近 10 年到 PUBLISHED——运营+人工）
2. ❌ Windows/Android 真机批次（清单已备）
3. 🔒 压测+三天稳定（用户生产资源）

升 PUBLIC_RELEASE_READY 还需（叠加）：D9 签名 / 法务文本 / ICP / 生产部署。
