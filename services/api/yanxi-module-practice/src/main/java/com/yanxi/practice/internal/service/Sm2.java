package com.yanxi.practice.internal.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * SM-2 变体（计划书 20.3）：quality 0-5 → EF/interval/repetitions/next_review_at 更新。
 * 参数可配置（间隔梯度/EF 下限/掌握阈值）；间隔吸附到 1/3/7/14/30/60/120 天梯度。
 * 纯逻辑——金集单测覆盖全分支（计划书 44 验收）。
 */
public final class Sm2 {

    public static final List<Integer> LADDER = List.of(1, 3, 7, 14, 30, 60, 120);
    public static final double EF_FLOOR = 1.3;
    public static final int MASTER_THRESHOLD = 3;

    public record State(double ef, int interval, int repetitions, boolean mastered) {}

    public record Update(State state, int intervalAfter, LocalDateTime nextReviewAt, boolean regressed) {}

    /**
     * 执行一次复习更新。
     *
     * @param q         质量 0-5（20.3 映射：做对快 5 / 独立对 4 / 提示对 3 / 看解析懂 2 / 错 1 / 连错或严重超时 0）
     * @param prev      当前状态（null = 新错题）
     * @param now       当前时间
     */
    public static Update review(int q, State prev, LocalDateTime now) {
        if (q < 0 || q > 5) {
            throw new IllegalArgumentException("quality 必须 0-5");
        }
        double ef = prev == null ? 2.50 : prev.ef();
        int interval = prev == null ? 0 : prev.interval();
        int reps = prev == null ? 0 : prev.repetitions();
        boolean wasMastered = prev != null && prev.mastered();
        boolean regressed;
        int newInterval;
        int newReps;
        if (q < 3) {
            // 错题回归：明天再见
            newReps = 0;
            newInterval = 1;
            regressed = wasMastered;
        } else {
            double newEf = Math.max(EF_FLOOR, ef + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)));
            ef = newEf;
            newReps = reps + 1;
            if (newReps == 1) {
                newInterval = 1;
            } else if (newReps == 2) {
                newInterval = 3;
            } else {
                newInterval = (int) Math.round(interval * newEf);
            }
            newInterval = snap(newInterval);
            regressed = false;
        }
        boolean mastered = !regressed && newReps >= MASTER_THRESHOLD && q >= 4;
        State state = new State(round2(ef), newInterval, newReps, mastered);
        return new Update(state, newInterval, now.plusDays(newInterval), regressed);
    }

    /** 吸附到最近梯度点（小于 1 取 1，大于 120 取 120）。 */
    public static int snap(int days) {
        int best = LADDER.get(0);
        for (int step : LADDER) {
            if (Math.abs(step - days) < Math.abs(best - days)) {
                best = step;
            }
        }
        return best;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private Sm2() {}
}
