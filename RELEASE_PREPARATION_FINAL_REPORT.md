# Release Preparation Final Report（RP Track 收口 · 2026-09-28）

> 轨道：Release Preparation（不再新增功能 Phase）。工作包 RP-1 → RP-6 全部执行完毕。
> 基线：commit `a36de4a`；check-all ALL GREEN（Java 157+/Python 35/前端 7）。
> 本报告回答唯一问题：**现在还差什么，才能放心让真实用户使用？**

---

## 一、已完成（本轮 RP Track）

| 工作包 | 交付 | Commit |
|---|---|---|
| RP-1 Gap Audit | `docs/release/RELEASE_GAP_AUDIT.md`（六面实测差距） | rp-1 commit |
| RP-2 Security Audit | **HIGH×1（答案泄漏）+ MEDIUM×3（附件越权/Sync device 欺骗/未发布题红线）全修复+回归测试**；`docs/security/RELEASE_SECURITY_AUDIT.md`（逐面人工审计：Auth/IDOR×9 域/Upload/SSRF/MinIO/AI Gateway/Sync/Admin/Answer Leak） | rp-2 commit |
| RP-3 验收清单 | `RELEASE_E2E_CHECKLIST.md`（API 层全 PASS 有证据）+ `WINDOWS_TEST_CHECKLIST.md`（20 项）+ `ANDROID_DEVICE_MATRIX.md`（18 项）+ 证据目录 | 56a84fa |
| RP-4 内容工具 | 覆盖 Dashboard（年份✅⚠❌/学科/题型/审核概览）+ 批量 KP/Pattern 绑定（不降 HV 标准）+ 审核下一题流 + admin /coverage 页 + ContentOpsIT | b364f33 |
| RP-5 Staging | **生产等价 compose 本机起栈全链验证**（7 容器 clean deploy/Flyway 22 迁移/Nginx 入口做题交卷/五容器重启恢复/备份恢复 RTO=3s 对账一致/资源快照）；redis command 数组形式修正（staging+prod） | bc26df9 |
| RP-6 收口 | API `/version` + 三端版本展示；账户导出/注销（39.7）；/legal 法务入口；TECH_DEBT 33 条 A/B/C/D 分类（A×2/B×8/C×20/D×3）；`RELEASE_CHECKLIST.md` | a36de4a |

## 二、未完成（全部为外部依赖，Agent 不可执行）

### Release Blocker（升 RC 前必须）

1. **内容库（A 类债 TD-016/022）**——PUBLISHED 仅 19 题 vs Gate 需求（408 近 10 年+数学三方案）。50 题金集 RAW 待人工审核；**无法替代的真人内容审核**（版权清权+HUMAN_VERIFIED 语义）。工具已就绪（RP-4），人工是瓶颈。
2. **Windows/Android 真机批次**——清单已备（20+18 项），需真机/设备（Windows 本机可做但需 GUI 操作留证；Android 需 ≥2 台设备）。
3. **压测+三天稳定运行**——需生产规格资源（🔒 用户 VPS）。

### Public 前（B 类债）

D9 Windows 签名证书（公开硬项）｜D1-LIVE AI（可选——RC 可无 AI）｜法务文本（隐私/协议——用户法务）｜ICP（随地区）｜监控栈部署｜TD-019 SM-2 参数后台化｜TD-023 LCP 真实测。

## 三、Release Blocker 汇总（唯一三类）

| 类 | 项 | 谁解锁 |
|---|---|---|
| 内容 | 批量审核→PUBLISHED（版权清权） | 用户/人工审核员 |
| 真机 | Windows 本机批次 + Android ≥2 台 | 用户设备 |
| 资源 | 压测/三天稳定（+公开前：VPS/DNS/SSL/签名/法务/ICP） | 用户购买/提供 |

## 四、需要用户操作（清单）

1. 内容：确认金集卷（2024 三卷 50 题）版权状态→审核台批量 HUMAN_VERIFIED→PUBLISH（RP-4 工具支撑）；后续按 RP-1 优先级扩 408 近 10 年。
2. Windows：本机按 `WINDOWS_TEST_CHECKLIST.md` 执行（安装包 `pnpm dist` 后）并归档截图。
3. Android：两台手机 Expo Go 扫码（`ANDROID_DEVICE_MATRIX.md`）。
4. 生产（公开时）：VPS+域名+SSL+D9 证书+法务文本+ICP——全部 🔒 停止条件。
5. （可选）AI：.env 填 Provider→`eval.d1_live --mode live`→开 flag（SOP §8）。
6. （建议）择机重跑 Mimosa 完整扫描（历次 python_ast_unavailable，人工审计已替代但不宣称等价）。

## 五、当前 Ready Level

### **STAGING_READY** ✅

- ENGINEERING_READY ✅（P0-P16+RP 全过）
- STAGING_READY ✅（生产等价栈 clean deploy/恢复链/备份全过 + 安全 HIGH/MED 清零）
- RELEASE_CANDIDATE ❌（差：内容+真机+压测）
- PUBLIC_RELEASE_READY ❌（叠加：签名/法务/ICP/生产）

## 六、Git 与状态

- 本地 commit：RP Track 全部入库（未 push——遵守禁令）。
- 禁令遵守确认：未新增功能 Phase；未接真实 LLM；未购买服务；未操作生产；未 push/tag/release。
- Mimosa：每次 commit 扫描；遗留 low 1 项（benchmark 种子随机——设计使然）；完整扫描多次未完成已在审计报告如实声明。

---

**结论**：Agent 可执行的发布准备工作全部完成。产品已达到 **STAGING_READY**——可以在 Staging 上真实测试；距真实用户使用还差三类外部解锁（人工内容审核、真机批次、生产资源）。停止，等待项目负责人决策。
