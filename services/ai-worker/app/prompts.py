"""Prompt Registry（用户指令 §二十四：Prompt/Schema 统一管理，接 API 前就绪）。

- 内置模板（PURPOSE_PROMPTS）：purpose → {version, template, variables, output_schema}；
- prompt_template 表（V720）可覆盖内置（ACTIVE 版本优先）——上线走 DB 灰度/回滚（23.5）；
- 渲染：{{variable}} 占位（缺失变量报错，不静默空串）。

Prompt 现在写好（§二十四），未来接真实 Provider 不再临时补。
"""

from __future__ import annotations

import re

_OUTPUT_SCHEMA_ANNOTATE = {
    "type": "object",
    "required": ["kpNames", "confidence", "reason"],
    "properties": {
        "kpNames": {"type": "array", "items": {"type": "string"}},
        "confidence": {"type": "number"},
        "reason": {"type": "string"},
    },
}

_OUTPUT_SCHEMA_EXPLAIN = {
    "type": "object",
    "required": ["explanation", "keySteps"],
    "properties": {
        "explanation": {"type": "string"},
        "keySteps": {"type": "array", "items": {"type": "string"}},
        "relatedKp": {"type": "string"},
    },
}

_OUTPUT_SCHEMA_WRONG = {
    "type": "object",
    "required": ["errorTypes", "reason"],
    "properties": {
        "errorTypes": {"type": "array", "items": {"type": "string"}},
        "reason": {"type": "string"},
    },
}

_OUTPUT_SCHEMA_DRAFT = {
    "type": "object",
    "required": ["draft"],
    "properties": {"draft": {"type": "string"}},
}

_OUTPUT_SCHEMA_SUBJECTIVE = {
    "type": "object",
    "required": ["items", "total_awarded", "confidence"],
    "properties": {
        "items": {
            "type": "array",
            "items": {
                "type": "object",
                "required": ["order", "awarded", "max", "verdict"],
                "properties": {
                    "order": {"type": "integer"},
                    "awarded": {"type": "number"},
                    "max": {"type": "number"},
                    "verdict": {"type": "string"},
                    "evidence": {"type": "string"},
                    "reason": {"type": "string"},
                },
            },
        },
        "total_awarded": {"type": "number"},
        "error_analysis": {"type": "object"},
        "kp_feedback": {"type": "array"},
        "confidence": {"type": "number"},
        "needs_human_review": {"type": "boolean"},
    },
}

_OUTPUT_SCHEMA_FILL = {
    "type": "object",
    "required": ["verdict", "confidence"],
    "properties": {
        "verdict": {"type": "string", "enum": ["CORRECT", "WRONG"]},
        "correct": {"type": "boolean"},
        "confidence": {"type": "number"},
        "reason": {"type": "string"},
    },
}

_OUTPUT_SCHEMA_VARIANT = {
    "type": "object",
    "required": ["stem", "answer", "options"],
    "properties": {
        "stem": {"type": "string"},
        "answer": {"type": "object"},
        "options": {"type": "array", "items": {"type": "object"}},
    },
}

# 各 purpose 的 Prompt 契约（Key/Version/变量/输出 Schema —— §二十四清单）
PURPOSE_PROMPTS: dict[str, dict] = {
    "ANNOTATE_KP": {
        "version": 1,
        "template": (
            "你是考研题库的知识点标注助手。为下列题目建议 1-3 个知识点。\n"
            "知识树候选（仅可从中选择）：{{kpCandidates}}\n"
            "题目：{{stem}}\n选项：{{options}}\n"
            "要求：只输出 JSON；kpNames 必须来自候选列表；置信度 0-1；"
            "结果仅作为候选，等待人工确认。"
        ),
        "variables": ["kpCandidates", "stem", "options"],
        "output_schema": _OUTPUT_SCHEMA_ANNOTATE,
    },
    "ANNOTATE_PATTERN": {
        "version": 1,
        "template": (
            "你是考研题库的考法标注助手。为下列题目建议 1-2 个考法。\n"
            "考法库候选（仅可从中选择）：{{patternCandidates}}\n"
            "题目：{{stem}}\n"
            "要求：只输出 JSON；patternNames 必须来自候选列表；结果仅作为候选，等待人工确认。"
        ),
        "variables": ["patternCandidates", "stem"],
        "output_schema": _OUTPUT_SCHEMA_ANNOTATE,
    },
    "LEARN_EXPLAIN": {
        "version": 1,
        "template": (
            "你是考研数学/408 的辅导老师。学生请求讲解（{{kind}}）。\n"
            "题目：{{stem}}\n正确答案：{{answer}}\n解析：{{explanation}}\n"
            "学生作答：{{userAnswer}}\n"
            "要求：只输出 JSON；讲解不超过 300 字；keySteps 按步骤列出；"
            "不得编造题目中不存在的信息。"
        ),
        "variables": ["kind", "stem", "answer", "explanation", "userAnswer"],
        "output_schema": _OUTPUT_SCHEMA_EXPLAIN,
    },
    "WRONG_REASON_SUGGEST": {
        "version": 1,
        "template": (
            "根据学生的错误模式建议错因标签（概念错误/计算错误/审题错误/记忆错误/方法错误/"
            "步骤遗漏/粗心/时间不足）。\n题目：{{stem}}\n学生答案：{{userAnswer}}\n"
            "正确答案：{{answer}}\n耗时：{{timeSpentMs}}ms\n只输出 JSON。"
        ),
        "variables": ["stem", "userAnswer", "answer", "timeSpentMs"],
        "output_schema": _OUTPUT_SCHEMA_WRONG,
    },
    "EXPLANATION_DRAFT": {
        "version": 1,
        "template": (
            "为下列考研真题起草解析（人工审核后才可发布；标记 AI 辅助）。\n"
            "题目：{{stem}}\n正确答案：{{answer}}\n知识点：{{kpNames}}\n"
            "要求：只输出 JSON；draft 含分步过程与考点总结；不超过 500 字。"
        ),
        "variables": ["stem", "answer", "kpNames"],
        "output_schema": _OUTPUT_SCHEMA_DRAFT,
    },
    "VARIANT_GENERATE": {
        "version": 1,
        "template": (
            "基于母题生成一道同考点变式题（更换数值与情境，题意明确、答案自洽）。\n"
            "母题：{{stem}}\n答案：{{answer}}\n考点：{{kpNames}}\n"
            "要求：只输出 JSON；options 为 4 个选项（key/text）。"
        ),
        "variables": ["stem", "answer", "kpNames"],
        "output_schema": _OUTPUT_SCHEMA_VARIANT,
    },
}

PURPOSE_PROMPTS["SUBJECTIVE_GRADE"] = {
    "version": 1,
    "template": (
        "你是考研阅卷老师。严格按评分标准逐项判分（禁止自创标准）\\n"
        "题目：{{stem}}\\n标准答案：{{answer}}\\n评分标准（Rubric）：{{rubric}}\\n"
        "学生作答（含步骤）：{{userAnswer}}\\n"
        "要求：只输出 JSON；items 与 Rubric 逐项对应（order/awarded/max/verdict/evidence）；"
        "total_awarded ≤ Rubric 总分；confidence 0-1；不确定时 needs_human_review=true。"
    ),
    "variables": ["stem", "answer", "rubric", "userAnswer"],
    "output_schema": _OUTPUT_SCHEMA_SUBJECTIVE,
}

PURPOSE_PROMPTS["FILL_BLANK_JUDGE"] = {
    "version": 1,
    "template": (
        "判定填空题学生答案与标准答案是否语义一致（L1 规范化与 L2 别名均未命中）。\\n"
        "题目：{{stem}}\\n标准答案：{{answer}}\\n别名：{{accepted}}\\n学生答案：{{userAnswer}}\\n"
        "要求：只输出 JSON；verdict ∈ CORRECT/WRONG；confidence 0-1（<0.9 时系统按存疑处理）。"
    ),
    "variables": ["stem", "answer", "accepted", "userAnswer"],
    "output_schema": _OUTPUT_SCHEMA_FILL,
}

_VAR_PATTERN = re.compile(r"\{\{(\w+)\}\}")


class UnknownPurposeError(KeyError):
    pass


def prompt_for(purpose: str, db_loader=None) -> dict:
    """取 purpose 的 Prompt 契约：DB ACTIVE 版本优先，回落内置。"""
    if db_loader is not None:
        try:
            rows = db_loader(
                "SELECT version, template, variables FROM prompt_template "
                "WHERE purpose=%s AND status='ACTIVE' ORDER BY version DESC LIMIT 1",
                (purpose,),
            )
            if rows:
                r = rows[0]
                return {
                    "version": int(r["version"]),
                    "template": r["template"],
                    "variables": r.get("variables") or [],
                    "output_schema": PURPOSE_PROMPTS.get(purpose, {}).get("output_schema"),
                    "source": "db",
                }
        except Exception:
            pass
    if purpose not in PURPOSE_PROMPTS:
        raise UnknownPurposeError(purpose)
    return {**PURPOSE_PROMPTS[purpose], "source": "builtin"}


def render(template: str, variables: dict) -> str:
    """{{var}} 渲染；缺失变量显式报错（不静默空串）。"""

    def sub(m: re.Match) -> str:
        key = m.group(1)
        if key not in variables:
            raise KeyError(f"Prompt 变量缺失：{key}")
        return str(variables[key])

    return _VAR_PATTERN.sub(sub, template)


def output_schema_for(purpose: str) -> dict | None:
    spec = PURPOSE_PROMPTS.get(purpose)
    return spec.get("output_schema") if spec else None
