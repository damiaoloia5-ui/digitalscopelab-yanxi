package com.yanxi.grading.internal.service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import com.yanxi.aibridge.internal.service.AiBridgeClient;
import com.yanxi.aibridge.internal.service.AiFlagService;

/**
 * 填空三级判定链（计划书 22.7）：
 * L1 规范化精确/数值匹配（零 AI）→ L2 accepted 别名（零 AI）→ L3 AI 语义判定（Mock，置信门控）。
 * 红线：L3 仅在前两层失败时调用——aiCallCount 账本供测试断言"前两层路径零 AI 调用"。
 * L3 confidence < 0.9 → INDETERMINATE（存疑：不给负反馈，进人工路径）。
 */
@Service
public class BlankJudgeService {

    /** L3 生效置信阈值（45.2：声明 ≥0.9 的样本正确率 ≥0.9）。 */
    public static final double L3_CONFIDENCE_THRESHOLD = 0.9;

    private final ObjectProvider<AiBridgeClient> bridgeProvider;

    private final ObjectProvider<AiFlagService> flagProvider;

    /** AI 调用计数（内存账本：单测/E2E 断言零调用；生产审计在 worker ai_call_log）。 */
    private final AtomicLong aiCallCount = new AtomicLong();

    public BlankJudgeService(
            ObjectProvider<AiBridgeClient> bridgeProvider, ObjectProvider<AiFlagService> flagProvider) {
        this.bridgeProvider = bridgeProvider;
        this.flagProvider = flagProvider;
    }

    public long aiCallCount() {
        return aiCallCount.get();
    }

    public record Outcome(String result, int layer, Double confidence, String reason) {

        public static Outcome correct(int layer) {
            return new Outcome("CORRECT", layer, null, null);
        }

        public static Outcome wrong(int layer, String reason) {
            return new Outcome("WRONG", layer, null, reason);
        }
    }

    public Outcome judge(String expected, List<String> accepted, String user) {
        if (user == null || user.isBlank()) {
            return Outcome.wrong(1, "空答案");
        }
        // L1：规范化精确/数值匹配（零 AI）
        if (BlankNormalizer.matches(expected, user)) {
            return Outcome.correct(1);
        }
        // L2：别名表（schema accepted + qb_answer_alias 由调用方合并；零 AI）
        if (accepted != null) {
            for (String alias : accepted) {
                if (alias != null && BlankNormalizer.matches(alias, user)) {
                    return Outcome.correct(2);
                }
            }
        }
        // L3：AI 语义判定（仅前两层失败；Mock/真实由 Provider 决定；Flag 门控）
        if (bridgeProvider == null || flagProvider == null) {
            return Outcome.wrong(1, "L1/L2 未命中且 AI 判定不可用（按错处理，保守）");
        }
        AiBridgeClient bridge = bridgeProvider.getIfAvailable();
        AiFlagService flags = flagProvider.getIfAvailable();
        if (bridge == null || flags == null || !flags.isFeatureEnabled("AI_GRADING_ENABLED")) {
            return Outcome.wrong(1, "L1/L2 未命中且 AI 判定未启用（按错处理，保守）");
        }
        aiCallCount.incrementAndGet();
        try {
            Map<String, Object> r = bridge.task(
                    "FILL_BLANK_JUDGE",
                    Map.of(
                            "stem",
                            "", // 调用方可在需要时扩展题干上下文
                            "answer",
                            expected == null ? "" : expected,
                            "accepted",
                            accepted == null ? "[]" : String.join(";", accepted),
                            "userAnswer",
                            user));
            Object structured = r.get("structured");
            if (structured instanceof Map<?, ?> m) {
                double confidence = m.get("confidence") instanceof Number n ? n.doubleValue() : 0;
                boolean aiCorrect =
                        Boolean.TRUE.equals(m.get("correct")) || "CORRECT".equals(String.valueOf(m.get("verdict")));
                String reason = String.valueOf(m.get("reason"));
                if (confidence < L3_CONFIDENCE_THRESHOLD) {
                    return new Outcome("INDETERMINATE", 3, confidence, reason);
                }
                return new Outcome(aiCorrect ? "CORRECT" : "WRONG", 3, confidence, reason);
            }
        } catch (Exception e) {
            // L3 失败 → 存疑（不冤枉用户，不静默判错）
            return new Outcome("INDETERMINATE", 3, null, "AI 判定不可用：" + e.getMessage());
        }
        return new Outcome("INDETERMINATE", 3, null, "AI 判定输出不合规");
    }
}
