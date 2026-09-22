package com.yanxi.practice.internal.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 掌握度 v2 纯函数（计划书 21.2——P10 替换 P6 规则版）：
 * recent_acc（90 天指数衰减，半衰期 30 天）/long_acc（拉普拉斯平滑）/speed_score（期望/实际 clamp 1.15）
 * /hint_penalty（提示做对按 0.5 次对）/consec_pen（连续 n 错 ×max(0.5,1-0.15n)）
 * /memory_decay（exp(-Δdays/45)，下限 0.3）。
 * 权重与参数集中在 pf_mastery_config（V740）——纯函数单测覆盖因子敏感性/衰减/惩罚（48.P10）。
 */
public final class MasteryFormula {

    /** 默认参数（配置表缺省兜底；校准后由 pf_mastery_config 覆盖）。 */
    public record Params(
            double wRecent,
            double wLong,
            double wSpeed,
            double wHint,
            double wRetention,
            int recentWindowDays,
            double recentHalfLifeDays,
            double speedCap,
            double consecFloor,
            double consecStep,
            double decayTauDays,
            double decayFloor) {

        public static Params defaults() {
            return new Params(0.45, 0.20, 0.15, 0.15, 0.05, 90, 30, 1.15, 0.5, 0.15, 45, 0.3);
        }
    }

    /** 单条 attempt 聚合输入（已按 KP 归属过滤）。 */
    public record AttemptFact(
            LocalDateTime at, boolean correct, boolean usedHint, Integer expectedSeconds, Long actualMs) {}

    /** 计算结果：mastery ∈ [0,1] + 因子构成（可解释性——21.3 下钻五因子可视化）。 */
    public record Result(
            double mastery,
            double recentAcc,
            double longAcc,
            double speedScore,
            double hintPenalty,
            double retention,
            double consecPen,
            double memoryDecay,
            double raw,
            int sampleCount) {}

    public static Result compute(List<AttemptFact> facts, LocalDateTime now, Params p) {
        if (facts == null || facts.isEmpty()) {
            return new Result(0, 0, 0, 0, 1, 0, 1, 0.3, 0, 0);
        }
        LocalDateTime cutoff = now.minusDays(p.recentWindowDays());
        double weightedCorrect = 0;
        double weightedTotal = 0;
        long correct = 0;
        double hintWeightedCorrect = 0;
        double hintWeightedTotal = 0;
        double speedSum = 0;
        int speedCount = 0;
        int consecutiveWrong = 0;
        int maxConsecutiveWrong = 0;
        LocalDateTime lastAt = facts.get(0).at();
        // 复习保持率：SM-2 到期后仍做对的比例（approximate：到期未错的比例）
        int dueReviews = 0;
        int heldReviews = 0;
        boolean prevWrong = false;
        for (AttemptFact f : facts) {
            if (f.at().isAfter(lastAt)) {
                lastAt = f.at();
            }
            if (f.at().isAfter(cutoff)) {
                double w = Math.pow(0.5, Duration.between(f.at(), now).toHours() / 24.0 / p.recentHalfLifeDays());
                weightedTotal += w;
                if (f.correct()) {
                    weightedCorrect += w;
                }
            }
            if (f.correct()) {
                correct++;
                // 提示做对按 0.5 次对（21.2）
                hintWeightedCorrect += f.usedHint() ? 0.5 : 1.0;
            }
            hintWeightedTotal++;
            if (f.expectedSeconds() != null && f.expectedSeconds() > 0 && f.actualMs() != null && f.actualMs() > 0) {
                double ratio = (f.expectedSeconds() * 1000.0) / f.actualMs();
                speedSum += Math.min(Math.max(ratio, 0), p.speedCap());
                speedCount++;
            }
            if (prevWrong) {
                dueReviews++;
                if (f.correct()) {
                    heldReviews++;
                }
            }
            if (f.correct()) {
                consecutiveWrong = 0;
            } else {
                consecutiveWrong++;
                maxConsecutiveWrong = Math.max(maxConsecutiveWrong, consecutiveWrong);
            }
            prevWrong = !f.correct();
        }
        double recentAcc = weightedTotal == 0 ? 0 : weightedCorrect / weightedTotal;
        double longAcc = (correct + 1.0) / (facts.size() + 2.0);
        double speedScore = speedCount == 0 ? 0 : speedSum / speedCount;
        double hintPenalty = hintWeightedTotal == 0 ? 1 : hintWeightedCorrect / hintWeightedTotal;
        double retention = dueReviews == 0 ? 0 : (double) heldReviews / dueReviews;
        double consecPen = Math.max(p.consecFloor(), 1 - p.consecStep() * maxConsecutiveWrong);
        double raw = p.wRecent() * recentAcc
                + p.wLong() * longAcc
                + p.wSpeed() * speedScore
                + p.wHint() * hintPenalty
                + p.wRetention() * retention;
        double days = Duration.between(lastAt, now).toHours() / 24.0;
        double memoryDecay = Math.max(p.decayFloor(), Math.exp(-days / p.decayTauDays()));
        double mastery = raw * consecPen * memoryDecay;
        return new Result(
                clamp01(mastery),
                clamp01(recentAcc),
                clamp01(longAcc),
                speedScore, // 已按 cap 截断（可 >1：做得多快给奖励分，21.2 clamp(…,0,1.15)）
                clamp01(hintPenalty),
                clamp01(retention),
                consecPen,
                memoryDecay,
                clamp01(raw),
                facts.size());
    }

    /** 展示分级（21.2）：0 未接触 / 1-39 薄弱 / 40-59 一般 / 60-79 良好 / 80-100 精通。 */
    public static String grade(double mastery) {
        int score = (int) Math.round(100 * mastery);
        if (score == 0) {
            return "UNTOUCHED";
        }
        if (score < 40) {
            return "WEAK";
        }
        if (score < 60) {
            return "FAIR";
        }
        if (score < 80) {
            return "GOOD";
        }
        return "STRONG";
    }

    public static Map<String, Object> components(Result r) {
        return Map.of(
                "recentAcc", round4(r.recentAcc()),
                "longAcc", round4(r.longAcc()),
                "speedScore", round4(r.speedScore()),
                "hintPenalty", round4(r.hintPenalty()),
                "retention", round4(r.retention()),
                "consecPen", round4(r.consecPen()),
                "memoryDecay", round4(r.memoryDecay()),
                "raw", round4(r.raw()),
                "sampleCount", r.sampleCount());
    }

    private static double clamp01(double v) {
        return Math.max(0, Math.min(1, v));
    }

    private static double round4(double v) {
        return Math.round(v * 10000) / 10000.0;
    }

    private MasteryFormula() {}
}
