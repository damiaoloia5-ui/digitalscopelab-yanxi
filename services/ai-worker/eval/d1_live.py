"""D1-LIVE Evaluation Harness（§七：只完成 Harness，不执行真实收费测试）。

未来流程（§二十二）：用户配置 Provider → Admin 启用路由 → 一键运行本 Harness
→ Benchmark PASS → 开启 Feature Flag → 无需改业务代码。

能力覆盖（§七清单）：408 知识点分类 / QuestionPattern 分类 / Explanation Draft /
Error Analysis / JSON Structured Output / 数学公式理解 / Variant Generation。
指标（§七清单）：Schema 成功率 / 内容正确率 / 幻觉率 / 延迟 / Token / 成本 /
重试率 / fallback 比例。

当前语义：mock 模式全流程自检（工程验收）；live 模式在无 Provider 配置时
显式拒绝（PROVIDER_NOT_CONFIGURED——绝不静默发真实请求，§二十五成本为 0）。
"""

from __future__ import annotations

import argparse
import asyncio
import json
import re
import time
from dataclasses import dataclass, field
from pathlib import Path

from app.flags import real_provider_configured
from app.gateway import DefaultAIModelGateway, errors
from app.gateway.base import ChatMessage, ChatRequest
from app.prompts import output_schema_for, prompt_for, render

CAPABILITIES = [
    "KP_CLASSIFY_408",
    "PATTERN_CLASSIFY",
    "EXPLANATION_DRAFT",
    "ERROR_ANALYSIS",
    "JSON_STRUCTURED",
    "MATH_FORMULA",
    "VARIANT_GEN",
]

# 每能力样例（mock 自检样本；D1-LIVE 真实跑时扩充为评测集全集）
_SAMPLES: dict[str, list[dict]] = {
    "KP_CLASSIFY_408": [{
        "purpose": "ANNOTATE_KP",
        "variables": {"kpCandidates": "1:线性表 2:树与二叉树 3:图",
                      "stem": "二叉树的中序遍历", "options": "[]"}}],
    "PATTERN_CLASSIFY": [{
        "purpose": "ANNOTATE_PATTERN",
        "variables": {"patternCandidates": "1:遍历实现 2:复杂度分析",
                      "stem": "非递归中序遍历的栈实现"}}],
    "EXPLANATION_DRAFT": [{"purpose": "EXPLANATION_DRAFT", "variables": {
        "stem": "求极限", "answer": "A", "kpNames": "极限"}}],
    "ERROR_ANALYSIS": [{"purpose": "WRONG_REASON_SUGGEST", "variables": {
        "stem": "求极限", "userAnswer": "B", "answer": "A", "timeSpentMs": "30000"}}],
    "JSON_STRUCTURED": [{
        "purpose": "LEARN_EXPLAIN",
        "variables": {"kind": "CONCEPT", "stem": "夹逼定理", "answer": "A",
                      "explanation": "（见解析）", "userAnswer": "B"}}],
    "MATH_FORMULA": [{
        "purpose": "LEARN_EXPLAIN",
        "variables": {"kind": "STEPS", "stem": "计算积分", "answer": "A",
                      "explanation": "（见解析）", "userAnswer": "C"}}],
    "VARIANT_GEN": [{
        "purpose": "VARIANT_GENERATE",
        "variables": {"stem": "等差数列求和", "answer": "A", "kpNames": "数列"}}],
}

# 报告输出目录（固定 eval/reports/ 内，文件名仅允许安全字符——无路径穿越面）
REPORTS_DIR = Path(__file__).resolve().parent / "reports"
_SAFE_NAME = re.compile(r"^[A-Za-z0-9_.-]+$")


@dataclass
class CapabilityReport:
    capability: str
    samples: int = 0
    schema_ok: int = 0
    latency_ms_sum: float = 0.0
    tokens_sum: int = 0
    retries: int = 0
    fallbacks: int = 0
    errors: list[str] = field(default_factory=list)

    def metrics(self) -> dict:
        n = max(self.samples, 1)
        return {
            "samples": self.samples,
            "schema_success_rate": round(self.schema_ok / n, 4),
            # live 模式由人工/GT 比对填充；mock 模式无意义标 None
            "content_accuracy": None,
            "hallucination_rate": None,
            "latency_ms_avg": round(self.latency_ms_sum / n, 1),
            "tokens_avg": round(self.tokens_sum / n, 1),
            "cost_cents_total": 0,
            "retry_rate": round(self.retries / n, 4),
            "fallback_rate": round(self.fallbacks / n, 4),
            "errors": self.errors[:5],
        }


async def run_async(mode: str) -> dict:
    """mode=mock 全链自检（MOCK 零外呼）；mode=live 真实 Provider（未配置则拒绝）。"""
    if mode == "live" and not real_provider_configured():
        return {
            "status": "PROVIDER_NOT_CONFIGURED",
            "message": "D1-LIVE 需要真实 Provider（env YANXI_LLM_*）——"
            "配置后重跑；当前未发送任何真实请求（成本 0）",
        }
    gateway = DefaultAIModelGateway()
    reports: dict[str, dict] = {}
    for cap in CAPABILITIES:
        report = CapabilityReport(capability=cap)
        for sample in _SAMPLES[cap]:
            purpose = sample["purpose"]
            spec = prompt_for(purpose)
            try:
                prompt_text = render(spec["template"], sample["variables"])
            except KeyError as exc:
                report.errors.append(f"prompt variable missing: {exc}")
                continue
            request = ChatRequest(
                purpose=purpose,
                messages=[ChatMessage(role="user", content=prompt_text)],
                response_schema=output_schema_for(purpose),
            )
            report.samples += 1
            started = time.monotonic()
            try:
                result = await gateway.chat(request)
                report.latency_ms_sum += (time.monotonic() - started) * 1000
                report.tokens_sum += result.usage.input_tokens + result.usage.output_tokens
                if result.structured is not None:
                    report.schema_ok += 1
            except errors.AiError as exc:
                report.errors.append(f"{type(exc).__name__}: {exc}")
        reports[cap] = report.metrics()
    return {
        "mode": mode,
        "status": "OK",
        "capabilities": reports,
        "note": (
            "mock 模式为工程自检"
            "（content_accuracy/hallucination_rate 需 live 模式 + 评测集 GT）"
        ),
        "generated_at": time.strftime("%Y-%m-%dT%H:%M:%S"),
    }


def run(mode: str = "mock") -> dict:
    return asyncio.run(run_async(mode))


def main() -> int:
    parser = argparse.ArgumentParser(description="D1-LIVE Benchmark Harness")
    parser.add_argument("--mode", choices=["mock", "live"], default="mock")
    parser.add_argument(
        "--out", default="-", help="报告文件名（固定写 eval/reports/，默认 stdout）"
    )
    args = parser.parse_args()
    report = run(args.mode)
    text = json.dumps(report, ensure_ascii=False, indent=1)
    if args.out == "-":
        print(text)
    else:
        if not _SAFE_NAME.match(args.out):
            raise SystemExit("报告文件名仅允许字母数字._-（固定写入 eval/reports/）")
        REPORTS_DIR.mkdir(parents=True, exist_ok=True)
        (REPORTS_DIR / args.out).write_text(text, encoding="utf-8")
        print(f"written: {REPORTS_DIR / args.out}")
    return 0 if report.get("status") == "OK" else 2


if __name__ == "__main__":
    raise SystemExit(main())
