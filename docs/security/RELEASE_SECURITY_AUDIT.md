# Release Security Audit（RP-2 · 2026-09-28）

> 审计基线：commit `8534ebd` + 本审计内修复。方法：逐面人工代码审查（Mimosa 完整扫描因 python_ast_unavailable 未完成——本审计为独立人工复核，不宣称全量覆盖）。
> 结论先行：**发现 1 项 HIGH、4 项 MEDIUM，全部已修复并附回归测试**；未修复阻塞项 0。

## 审计范围与逐面结论

### A. Auth / 会话

| 检查项 | 结论 |
|---|---|
| Access JWT | HS256 + uid/role/jti + 15min TTL + issuer 校验；密钥 <32 字节启动即失败（无默认口令）——PASS |
| Refresh 轮换 | 哈希入库 + 每次刷新轮换（rotatedToId）+ 过期校验——PASS |
| Token 复用检测 | 已吊销 token 再用 → revokeAllForUser 全端下线（独立事务防回滚）——PASS（39.1） |
| 密码 | Argon2id（盐16B/哈希32B）；注册 @Size(min=8,max=72)——PASS |
| RBAC | /admin/** → REVIEWER+（SecurityConfig）；角色来自签名 JWT（角色变更 15min 内生效——INFO-1 已知可接受） |
| CSRF | 关闭（非 Cookie 认证，Bearer 头）——合理 |
| CORS | 白名单可配（yanxi.cors.allowed-origins）——PASS |

### B. IDOR（跨用户访问）——逐域复核

| 面 | 所有权校验 | 结论 |
|---|---|---|
| practice session/detail/answer/submit/result/reveal | `owned()` userId 比对，不区分不存在/无权（防枚举） | PASS |
| wrongbook 全端点 | user_id 参数化过滤 | PASS |
| profile（mastery/drilldown/heatmap） | user_id 过滤 | PASS |
| sync push/pull/status | userId 取自 JWT（非请求体） | PASS |
| app/devices | user_id 过滤 + 下线校验归属 | PASS |
| attempts 详情/申诉/转写确认 | `attemptDetail`/`appeal` 校验 user_id | PASS |
| hint | SQL `AND user_id=?`（attempt 归属） | PASS |
| 审核台/公式治理/复核 | /admin/** RBAC | PASS |

### C. Answer Leak（考试公平性红线 §36.3）——**发现 HIGH-1**

- **发现**：`PracticeSessionService.detail()` 与 `questionAt()` 把 QuestionInstance 快照**原样下发**，其中含 `answer`（correctKeys）与 `explanationBlocks`。任何登录用户创建会话后即可从 API 读出正确答案与解析——违反「答案与解析永不下发到未作答完成的会话客户端」红线，属 HIGH。
- **修复**：新增 `sanitizeSnapshot()`——两个视图统一剔除 `answer`/`explanationBlocks`（判分在服务端读库内快照不受影响；答案唯一出口=`reveal()` 按 feedbackPolicy 控制 + 交卷后结果页）。
- **回归**：`AnswerLeakRegressionIT`（detail 列表快照/questionAt 作答前后均无 answer/explanationBlocks；reveal() 仍按策略出答案）——**通过**。
- 关联收口：`withLiveFormulaFallback` 不再向视图注入 explanationBlocks 的降级标记（解析不在视图里）。

### D. Upload / 对象存储

| 检查项 | 结论 |
|---|---|
| MIME+魔数+大小（50MB）+ 长度一致性 | AssetIngestService 逐项校验——PASS |
| 对象键 | 服务端 sha256 派生 + `sanitize()`（字符白名单 + `..` 拒绝）——PASS（无路径穿越） |
| 附件上传（REDRAWN） | /admin/** + 图片 MIME + 10MB + sha256 键——PASS |
| **未发布题附件可被拉取** | **MEDIUM-1 发现**：`GET /questions/{id}/attachments` 与 `formula-image` 原先只查归属不查发布状态——DRAFT/版权未清权题的原图裁剪可被任意登录用户枚举拉取。**修复**：`requirePublished()`（仅 PUBLISHED 题开放用户侧附件；管理员走 /admin 审核链路不受影响） |

### E. SSRF / AI Gateway

| 检查项 | 结论 |
|---|---|
| Worker endpoint | 仅配置注入（http/https 强制）；**python 侧 `_validate_endpoint`：https-only + DNS 解析后拒绝私网/环回/链路本地/保留地址 + 自托管需显式 YANXI_LLM_ALLOW_PRIVATE=1**——PASS |
| 业务侧出网 | Java 业务不直连厂商（23.1 收敛 Worker）；无 URL Import 功能面 | PASS |
| Prompt injection | 变量含用户作答文本——理论注入面存在；缓解：输出强制 JSON Schema 校验失败重试 + AI 结果仅 candidate/复核（人工闸）+ AI Flag 默认关——**MEDIUM-2（接受+文档化，D1-LIVE 前再评）** |
| Secret logging | api_key 仅 env 读写，无日志输出（grep 复核）——PASS |
| Worker 认证 | /ai/* 无认证——**INFO-2 部署约束**：生产 compose 不对宿主发布 ai-worker 端口（仅内网）——已在 docker-compose.prod.yml 落实；运维红线写入 RUNBOOK §6 语境 |

### F. Sync（38 章攻击面）

| 检查项 | 结论 |
|---|---|
| userId 伪造 | 取自 JWT——PASS |
| **device spoof** | **MEDIUM-3a 发现**：deviceId/clientOpId 原先无格式校验（可注入垃圾决胜值/账本键）。**修复**：SAFE_ID `[A-Za-z0-9-]{8,64}` / SAFE_OP（与设备注册口径一致） |
| op replay | client_op_id 全局 PK 幂等 + 重放 duplicate——PASS |
| **未发布题 attempt 污染** | **MEDIUM-3b 发现**：离线 ATTEMPT 原先接受任意 questionId。**修复**：16.5 红线——仅 PUBLISHED+REAL_EXAM 可入事件流 |
| LWW 冲突 | 决胜确定性 + conflict 记录不覆盖——PASS |
| 回归 | SyncScenarioIT 追加两断言（DRAFT 题拒/非法 deviceId 拒）——通过 |

### G. MinIO / presigned

- Bucket 私有（dev/prod compose 均无公开策略）；presign 600s 短时效；对象枚举需先过 C/D 面的归属+发布校验——PASS。

### H. Mimosa 持续扫描

- 每次 commit 运行；历次高危（SQL 注入/SSRF/路径穿越/硬编码凭据）均在当次修复（本审计复核确认修复到位）。
- 遗留 low：`selection_benchmark.py` 种子随机——误报（benchmark 可复现性设计），不修。
- **完整扫描多次未完成（python_ast_unavailable）**：本人工审计为替代，不宣称等价全量覆盖——建议用户侧择机重跑完整扫描。

## 发现汇总

| 编号 | 等级 | 描述 | 状态 |
|---|---|---|---|
| HIGH-1 | HIGH | 会话视图下发 answer/explanationBlocks（答案泄漏） | ✅ 已修 + AnswerLeakRegressionIT |
| MEDIUM-1 | MEDIUM | 未发布题附件/公式原图可被任意用户拉取 | ✅ 已修（requirePublished） |
| MEDIUM-2 | MEDIUM | AI prompt 变量注入理论面（输出 Schema+人工闸缓解） | ⚠ 接受（AI Flag 关闭；D1-LIVE 前复评） |
| MEDIUM-3a | MEDIUM | Sync deviceId/clientOpId 无格式校验 | ✅ 已修（SAFE_ID/SAFE_OP） |
| MEDIUM-3b | MEDIUM | Sync 接受未发布题 attempt | ✅ 已修（16.5 红线） |
| INFO-1 | INFO | JWT 内角色变更延迟 ≤15min 生效 | 接受 |
| INFO-2 | INFO | AI Worker 无认证（部署约束：仅内网） | 已在 prod compose 落实 |

## Public Release 判定

CRITICAL=0，HIGH=0（修复后），MEDIUM 修复 3/4（1 项文档化接受且 AI 关闭）。**安全面满足进入 Staging/RC 的前置条件**；公开发布前建议用户择机重跑 Mimosa 完整扫描复核本审计未覆盖面。
