"""保守题目切分（计划书 14.1 S8 / Phase2 指令第十节）。

原则：规则 + 题号模式优先；不确定即 NEEDS_MANUAL（人工切题），
绝不让"一道切两道/两道合一道"静默流向下游。
"""

from __future__ import annotations

import re

# 数学卷 "（1）" / 408 "1．"
_Q_PAREN = re.compile(r"^[（(](\d{1,2})[）)]")
_Q_DOT = re.compile(r"^(\d{1,2})[．.](?!\d)")
_SECTION = re.compile(r"^[一二三]、")
_OPTION = re.compile(r"^[（(]?([A-D])[）)．.]")

SINGLE_CHOICE = "SINGLE_CHOICE"
COMPREHENSIVE = "COMPREHENSIVE"


def classify_line(text: str) -> dict | None:
    """行级分类：题号起点 / 大题节 / 选项；否则 None（普通行）。"""
    s = (text or "").strip()
    if not s:
        return None
    if m := _Q_PAREN.match(s):
        return {"kind": "question", "no": int(m.group(1))}
    if m := _Q_DOT.match(s):
        return {"kind": "question", "no": int(m.group(1))}
    if _SECTION.match(s):
        sec = s
        if "单项选择题" in sec or "选择题" in sec:
            return {"kind": "section", "section": SINGLE_CHOICE}
        if "综合" in sec or "解答" in sec:
            return {"kind": "section", "section": COMPREHENSIVE}
        return {"kind": "section", "section": "OTHER"}
    if m := _OPTION.match(s):
        return {"kind": "option", "key": m.group(1)}
    return None


def split_questions(blocks: list[dict]) -> dict:
    """
    输入：整卷合并后的文本块（带 page/bbox/label），按阅读序。
    输出：{"questions": [{no, section, pages, bboxes, blocks, options}],
           "ambiguous": [str]} —— ambiguous 非空即需人工切题（保守）。
    """
    questions: list[dict] = []
    current: dict | None = None
    current_section = None
    ambiguous: list[str] = []
    prev_no = 0

    def close(q: dict) -> None:
        if q["blocks"]:
            questions.append(q)

    TEXT_LABELS = ("text", "paragraph", "title", "header", "doc_title", "paragraph_title")
    for b in blocks:
        if b.get("label") not in TEXT_LABELS:
            continue
        text = b.get("content") or ""
        cls = classify_line(text)
        if cls and cls["kind"] == "section":
            current_section = cls["section"]
            continue
        if cls and cls["kind"] == "question":
            if current:
                close(current)
            no = cls["no"]
            # 保守校验：单选区题号应递增（1..40 / 1..10）；综合区 17.. 或 41..
            if current_section == SINGLE_CHOICE and no != prev_no + 1 and prev_no > 0 and no != 1:
                ambiguous.append(f"题号非递增：{prev_no} -> {no}（page={b.get('page')}）")
            prev_no = no if current_section == SINGLE_CHOICE else prev_no
            current = {"no": no, "section": current_section, "pages": [b.get("page")],
                       "bboxes": [b.get("bbox")], "blocks": [b], "options": []}
            continue
        if current is None:
            continue  # 题区之外的页眉/说明
        if cls and cls["kind"] == "option":
            current["options"].append({"key": cls["key"], "block": b})
        current["blocks"].append(b)
        if b.get("page") not in current["pages"]:
            current["pages"].append(b.get("page"))  # 跨页题干：延续归属
        current["bboxes"].append(b.get("bbox"))
    if current:
        close(current)
    return {"questions": questions, "ambiguous": ambiguous}
