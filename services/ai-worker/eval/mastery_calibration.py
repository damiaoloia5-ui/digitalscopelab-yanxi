"""P10 掌握度校准脚本（48.P10：真实数据回放——MAE 与错题复发相关性 ≥ 规则版基线）。

方法：
- 从库读 user×KP 的 attempt 事实（gr_attempt × qb_question_kp）；
- 复现 Java MasteryFormula（同公式/参数）离线计算 v2 分数；
- 基线（规则版）：correct/(total) 平滑；
- 指标：v2 与基线分别和「后续复发（该 KP 后续又错）」的相关性（点二列相关近似）；
- 数据不足（<30 个有效 user×KP）时输出 DATA_INSUFFICIENT（不伪造结论）。

用法：python -m eval.mastery_calibration（读 YANXI_DB_* 环境变量；无库时 SKIP）。
"""

from __future__ import annotations

import json
import math
import os
import sys

import pymysql


def _connect() -> pymysql.connections.Connection:
    return pymysql.connect(
        host=os.environ.get("YANXI_MYSQL_HOST", "localhost"),
        port=int(os.environ.get("YANXI_MYSQL_PORT", "13306")),
        user=os.environ.get("YANXI_DB_USER", ""),
        password=os.environ.get("YANXI_DB_PASS", ""),
        database=os.environ.get("YANXI_MYSQL_DB", "yanxi"),
        charset="utf8mb4",
        cursorclass=pymysql.cursors.DictCursor,
    )


def mastery_v2(facts: list[dict], params: dict) -> float:
    """复现 Java MasteryFormula.compute（因子同序）。"""
    if not facts:
        return 0.0
    now = max(f["at"] for f in facts)
    cutoff_days = params["recent_window_days"]
    w_recent_total = w_recent_correct = 0.0
    correct = hint_correct = hint_total = 0
    consec = max_consec = 0
    for f in facts:
        age_days = (now - f["at"]).total_seconds() / 86400
        if age_days <= cutoff_days:
            w = 0.5 ** (age_days / params["recent_half_life_days"])
            w_recent_total += w
            if f["correct"]:
                w_recent_correct += w
        if f["correct"]:
            correct += 1
            hint_correct += 0.5 if f["used_hint"] else 1.0
        hint_total += 1
        consec = 0 if f["correct"] else consec + 1
        max_consec = max(max_consec, consec)
    recent_acc = w_recent_correct / w_recent_total if w_recent_total else 0
    long_acc = (correct + 1) / (len(facts) + 2)
    hint_penalty = hint_correct / hint_total if hint_total else 1
    consec_pen = max(params["consec_floor"], 1 - params["consec_step"] * max_consec)
    raw = (
        params["w_recent"] * recent_acc
        + params["w_long"] * long_acc
        + params["w_hint"] * hint_penalty
    )
    decay = max(params["decay_floor"], math.exp(-0 / params["decay_tau_days"]))
    return raw * consec_pen * decay


def rule_v1(facts: list[dict]) -> float:
    if not facts:
        return 0.0
    correct = sum(1 for f in facts if f["correct"])
    return (correct + 1) / (len(facts) + 2)


def point_biserial(scores: list[float], outcomes: list[int]) -> float | None:
    """点二列相关（score 连续 vs outcome 0/1）。"""
    n = len(scores)
    if n < 5:
        return None
    mean1 = sum(s for s, o in zip(scores, outcomes, strict=True) if o == 1) / max(sum(outcomes), 1)
    zeros = n - sum(outcomes)
    mean0 = sum(s for s, o in zip(scores, outcomes, strict=True) if o == 0) / max(zeros, 1)
    all_mean = sum(scores) / n
    ss = sum((s - all_mean) ** 2 for s in scores)
    if ss == 0:
        return None
    p = sum(outcomes) / n
    return (mean0 - mean1) * math.sqrt(p * (1 - p) * n / ss) if ss else None


def main() -> int:
    try:
        conn = _connect()
    except Exception:
        print(json.dumps({"status": "SKIP", "message": "数据库不可达（YANXI_DB_*）"}))
        return 3
    params = {
        "w_recent": 0.45, "w_long": 0.20, "w_hint": 0.15,
        "recent_window_days": 90, "recent_half_life_days": 30,
        "consec_floor": 0.5, "consec_step": 0.15,
        "decay_tau_days": 45, "decay_floor": 0.3,
    }
    with conn.cursor() as cur:
        cur.execute(
            "SELECT a.user_id, k.kp_node_id, a.created_at at, "
            "IF(a.result='CORRECT',1,0) correct, IF(a.hint_used_count>0,1,0) used_hint "
            "FROM gr_attempt a JOIN qb_question_kp k ON k.question_id=a.question_id "
            "ORDER BY a.user_id, k.kp_node_id, a.created_at"
        )
        rows = cur.fetchall()
    conn.close()
    groups: dict[tuple, list[dict]] = {}
    for r in rows:
        groups.setdefault((r["user_id"], r["kp_node_id"]), []).append(dict(r))
    v2_scores: list[float] = []
    v1_scores: list[float] = []
    outcomes: list[int] = []
    for facts in groups.values():
        if len(facts) < 2:
            continue
        split = max(1, len(facts) - 1)
        history, holdout = facts[:split], facts[split:]
        relapse = 0 if any(f["correct"] for f in holdout) else 1
        v2_scores.append(mastery_v2(history, params))
        v1_scores.append(rule_v1(history))
        outcomes.append(relapse)
    report = {
        "status": "OK",
        "user_kp_groups": len(groups),
        "evaluable_groups": len(outcomes),
        "relapse_rate": round(sum(outcomes) / len(outcomes), 4) if outcomes else None,
    }
    if len(outcomes) < 30:
        report["status"] = "DATA_INSUFFICIENT"
        report["message"] = (
            f"有效样本 {len(outcomes)} < 30——相关性结论不可信；"
            "随真实训练数据积累重跑（48.P10 校准门槛）"
        )
    report["corr_v2_relapse"] = point_biserial(v2_scores, outcomes)
    report["corr_rule_v1_relapse"] = point_biserial(v1_scores, outcomes)
    print(json.dumps(report, ensure_ascii=False, indent=1))
    return 0


if __name__ == "__main__":
    sys.exit(main())
