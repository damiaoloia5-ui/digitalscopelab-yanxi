# Release E2E Checklist（RP-3）

> 使用**真实数据库 + 真实题目**逐项实际验证。规则：实际执行并给出证据（命令/截图/响应摘录）才可标 PASS；
> 条件不足标 **NOT TESTED**——禁止假 PASS。执行环境记录在每次执行批次下。

## 执行环境（最近批次）

- 环境：本机 dev 栈（boot :8080 + MySQL 13306 + 真实库，真实 2024 金集卷/2017-408 卷）
- 执行人：Agent（RP-3 批次，2026-09-28）｜证据：`docs/release/evidence/`

---

## 1. 用户账户

| # | 项 | 方法 | 结果 | 证据 |
|---|---|---|---|---|
| 1.1 | 注册 | POST /auth/register（新邮箱） | ✅ PASS（历批次 E2E 反复验证） | P8-P13 E2E 日志 |
| 1.2 | 登录 | POST /auth/login → accessToken/refreshToken | ✅ PASS | 同上 |
| 1.3 | Token 刷新 | POST /auth/refresh（轮换） | ✅ PASS（AuthFlowIT） | IT |
| 1.4 | 旧 refresh 复用 | 复用已轮换 token → 全端下线 | ✅ PASS（AuthFlowIT：revokeAllForUser） | IT |
| 1.5 | 退出/多设备 | /app/devices 注册/心跳/下线 | ✅ PASS（P11 E2E：register/list/revoke/401） | p11 API 验证 |
| 1.6 | 权限矩阵 | USER 打 /admin/** → 403；REVIEWER 过 | ✅ PASS（SecurityBoundaryIT + OpsPermissionIT） | IT |
| 1.7 | 数据隔离 | USER_B 访问 USER_A session/wrongbook/attempt → 404 | ✅ PASS（各域 IT 内置断言） | IT |

## 2. 真题浏览与训练模式

| # | 项 | 结果 | 证据 |
|---|---|---|---|
| 2.1 | 查看真题（原卷结构） | ✅ PASS | P3 E2E |
| 2.2 | 原卷训练（PAPER） | ✅ PASS | P3/P6/P9 E2E |
| 2.3 | 专项训练（学科/章节/KP） | ✅ PASS | P4 E2E |
| 2.4 | 知识点训练（随机 N/未做/错题） | ✅ PASS | P4 E2E |
| 2.5 | Pattern 训练 | ✅ PASS（4 条 pattern 真实数据） | P4 E2E |
| 2.6 | 随机训练（seed 复现） | ✅ PASS（seed=12345 同序） | P5 E2E |
| 2.7 | Anti-Memory（安全洗牌/冷却） | ✅ PASS（24 排列属性测试+冷却排除） | P5 |
| 2.8 | 模拟组卷（蓝图/UNSATISFIABLE） | ✅ PASS | P5 E2E |
| 2.9 | 未发布题不可入训练（16.5 红线） | ✅ PASS | PracticeFlowIT + RP-2 MEDIUM-3b 修复 |

## 3. 作答

| # | 项 | 结果 | 证据 |
|---|---|---|---|
| 3.1 | 单选 | ✅ PASS | P3 E2E |
| 3.2 | 多选（全对/部分 PARTIAL） | ✅ PASS（P6 口径测试：3 题 1 对） | P6/P9 |
| 3.3 | 填空（L1 三级判定） | ✅ PASS（50%=0.5 L1 命中） | P9 E2E |
| 3.4 | 主观题（提交→PENDING_MANUAL→人工/复核） | ✅ PASS | P9 E2E 7 步 |
| 3.5 | 保存（幂等 clientOpId） | ✅ PASS（deduplicated=true） | P3 E2E |
| 3.6 | 刷新恢复（savedAnswer 回填） | ✅ PASS（AnswerLeakRegressionIT ③） | RP-2 |
| 3.7 | 暂停/继续 | ✅ PASS（PAUSED→start 恢复） | P3 E2E |
| 3.8 | 提交/结果页 | ✅ PASS（totalScore/accuracy/items） | P3 E2E |
| 3.9 | **答案不泄漏（36.3 红线）** | ✅ PASS（RP-2 HIGH-1 修复+回归） | AnswerLeakRegressionIT |

## 4. 错题

| # | 项 | 结果 | 证据 |
|---|---|---|---|
| 4.1 | 做错自动建档 | ✅ PASS | P6 E2E |
| 4.2 | 重练（review-session） | ✅ PASS | P6 E2E |
| 4.3 | SM-2 轨迹 1,1,3,7,1 | ✅ PASS | P6 E2E |
| 4.4 | 3 连对 MASTERED | ✅ PASS | P6 E2E |
| 4.5 | 再错回归 UNMASTERED | ✅ PASS | P6 E2E |
| 4.6 | 错误类型标注/筛选 | ✅ PASS（含中文标签） | P6 E2E |
| 4.7 | hint 阶梯+q 值联动 | ✅ PASS（跳级 400/计数 3） | P9 E2E |

## 5. 数据

| # | 项 | 结果 | 证据 |
|---|---|---|---|
| 5.1 | 学习统计对账 | ✅ PASS（库内重算一致） | P6 E2E |
| 5.2 | KP mastery v2（五因子） | ✅ PASS | P10 IT/E2E |
| 5.3 | 模考历史 | ✅ PASS（RANDOM+MOCK 入列） | P6 E2E |
| 5.4 | 收藏（toggle/训练） | ✅ PASS | P6 E2E |
| 5.5 | 高分值薄弱点/热力图数据面 | ✅ PASS | P10 |

## 6. 同步

| # | 项 | 结果 | 证据 |
|---|---|---|---|
| 6.1 | push 幂等（append-only/LWW/重放） | ✅ PASS（38.3 场景逐条） | P13 IT+E2E |
| 6.2 | pull 游标/status | ✅ PASS | P13 E2E |
| 6.3 | 离线题包构建+sha 防篡改 | ✅ PASS（19 题 sha 一致） | P13 E2E |
| 6.4 | **Web ↔ Windows 跨端** | ⏸ NOT TESTED（需 Windows 客户端真机批次一并执行：Web 做题→Windows pull/反向） | — |
| 6.5 | **Android ↔ Web 跨端** | ⏸ NOT TESTED（需 Android 真机） | — |
| 6.6 | 断网离线后恢复重试 | ⏸ NOT TESTED（客户端 outbox TD-033——服务端幂等已保证安全性） | — |

## 7. 设备/环境矩阵

| # | 项 | 结果 |
|---|---|---|
| 7.1 | Windows 安装/托盘/更新/DPI | 见 `WINDOWS_TEST_CHECKLIST.md`（**NOT TESTED** 待真机批次） |
| 7.2 | Android 真机 ≥2 型号 | 见 `ANDROID_DEVICE_MATRIX.md`（**NOT TESTED**） |
| 7.3 | 深色/高 DPI/125%/150% | NOT TESTED |

---

## 结论（RP-3 批次）

**API 层全链（1-5 + 6.1-6.3）：PASS**（历 Phase E2E + RP-2 回归共同覆盖，证据在案）。
**客户端真机项（6.4-6.5、7.x）：NOT TESTED**——等待 Windows/Android 真机批次（需用户设备或本地 GUI 操作）。
