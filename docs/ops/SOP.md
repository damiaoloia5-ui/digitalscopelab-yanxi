# 运营 SOP（Phase 14 · 48.P14 DoD）

> 原则：日常运营操作**全部在后台完成，禁止直接操作生产 DB**。
> 后台入口：`apps/admin` → 「运营台」（/ops）。权限：REVIEWER 及以上（SecurityConfig /admin/** 规则）。

## 1. 每日巡检（运营台 → 今日概览）

| 指标 | 位置 | 处置 |
|---|---|---|
| 审核/复核积压（ai_review_task、gr_subjective_review） | backlog 标签 | >50 → 排班清积压 |
| 公式 SUSPECT 数（qb_formula） | backlog 标签 | >0 → 「公式治理」页抽检裁决 |
| 管线卡死（RUNNING 超 2h） | backlog 标签 | 「采集管线」页单阶段重跑 |
| AI 成本（ai_call_log 汇总） | 概览卡 | 异常增长 → 「AI 管理」页查 byPurpose |
| 告警（op_alert OPEN） | 告警列表 | 逐条确认 → ACK |

## 2. 公告发布

运营台 → 「发布公告」→ 标题/内容/级别/受众（ALL/ADMIN/REVIEWER）→ 发布（默认 24h 窗口）。
用户侧 `GET /api/v1/announcements` 只读生效。下架：DELETE /admin/ops/announcements/{id}。

## 3. Feature Flag 灰度

运营台 → 「Feature Flag」开关：
- SIMPLE：直接开/关（ai.flag.* 全部默认关，见 P8 策略）。
- `USER_WHITELIST=123,456`：白名单用户生效。
- `USER_PERCENT=20`：hash(uid)%100 < 20 的用户生效（确定性分桶，同用户恒同结果）。
判定口径：`OpsCommandService.flagEnabledFor`（服务端唯一实现，端侧不自行判定）。

## 4. 用户反馈闭环

运营台 → 「用户反馈」→ 「处理」→ 填 resolution → RESOLVED。
（反馈来源：用户侧题目报错/答案可疑/公式渲染异常入口，16.4 反馈回路。）

## 5. 题库健康报表

`GET /admin/ops/question-health`：覆盖率（published/total）、KP 标注率、HUMAN_VERIFIED 率、
考法关联/AI 未验证数、公式治理分布、管线门禁 7 天分布——周报口径。

## 6. 审核效率（既有功能，P2/P7/P9 建成）

- 审核工作台（A/R/B/J/K 键盘流）
- 公式治理台（三键裁决）
- 批改复核台（申诉/低置信队列 → 改判写版本链）

## 7. 对账工具（运维可跑）

```
# 同步一致性（P13 DoD）：exit 0=OK
cd services/ai-worker && YANXI_DB_USER=... YANXI_DB_PASS=... uv run python -m eval.sync_consistency

# 掌握度校准（P10）：真实数据 ≥30 user×KP 后
uv run python -m eval.mastery_calibration

# 还原校验（P7 44.7）
uv run python eval/paper_fidelity.py
```

## 8. AI Provider 启用流程（用户配置密钥后，P8 恢复路径）

1. `.env` 填 `YANXI_LLM_ENDPOINT/YANXI_LLM_API_KEY`
2. `ai_model_route` 表启用 `openai-compat` 路由
3. `python -m eval.d1_live --mode live`（评测过门槛）
4. 运营台 → Feature Flag → 开 `ai.flag.AI_ENABLED` 及细分开关
