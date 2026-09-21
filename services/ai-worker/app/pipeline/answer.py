"""答案提取与匹配（计划书 14.4 / Phase2 指令第十一节）。

- 优先题号精确对齐（"一、单项选择题：1.B 2.D…" 风格答案块）
- 多来源答案不一致 → ANSWER_CONFLICT 高优先级人工审核；禁止多数投票静默覆盖
"""

from __future__ import annotations

import re

# "1.B" / "1．B" / "1、B"
_ANS_PAIR = re.compile(r"(\d{1,2})\s*[．.、]\s*([A-D])")


def extract_answer_key(text: str) -> dict[int, str]:
    """从答案段文本提取 题号→选项 映射（408 风格选择题答案页）。"""
    return {int(m.group(1)): m.group(2) for m in _ANS_PAIR.finditer(text or "")}


def match_answers(question_nos: list[int], candidates: list[dict[int, str]]) -> dict:
    """
    question_nos：切分出的题号集合；candidates：[{source: str, answers: {no: key}}]（≥1 个来源）。
    返回 {matches: {no: key|None}, conflicts: [no...], pending_manual: [no...]}。
    单一来源 → 直接收敛为候选答案（仍需人工确认）；多来源不一致 → conflict。
    """
    matches: dict[int, int | None] = {}
    conflicts: list[int] = []
    pending: list[int] = []
    for no in question_nos:
        vals: set[str] = set()
        for cand in candidates:
            if no in cand["answers"]:
                vals.add(cand["answers"][no])
        if not vals:
            matches[no] = None
            pending.append(no)
        elif len(vals) == 1:
            matches[no] = vals.pop()
        else:
            matches[no] = None
            conflicts.append(no)
    return {"matches": matches, "conflicts": conflicts, "pending_manual": pending}
