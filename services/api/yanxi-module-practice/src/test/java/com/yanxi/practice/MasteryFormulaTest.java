package com.yanxi.practice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import com.yanxi.practice.internal.service.MasteryFormula;
import com.yanxi.practice.internal.service.MasteryFormula.AttemptFact;
import com.yanxi.practice.internal.service.MasteryFormula.Params;
import com.yanxi.practice.internal.service.MasteryFormula.Result;

/**
 * 掌握度 v2 公式金集（48.P10：因子敏感性 / 时间衰减 / 提示惩罚 / 连续错惩罚 / 分级）。
 */
class MasteryFormulaTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 9, 22, 12, 0);

    private static AttemptFact fact(int daysAgo, boolean correct, boolean hint, Integer expectedSec, Long ms) {
        return new AttemptFact(NOW.minusDays(daysAgo), correct, hint, expectedSec, ms);
    }

    @Test
    void allCorrectFastNoHintScoresHigh() {
        List<AttemptFact> facts = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            facts.add(fact(i, true, false, 60, 40_000L)); // 快于期望
        }
        Result r = MasteryFormula.compute(facts, NOW, Params.defaults());
        assertThat(r.mastery()).isGreaterThan(0.75);
        assertThat(MasteryFormula.grade(r.mastery())).isIn("GOOD", "STRONG");
        assertThat(r.hintPenalty()).isEqualTo(1.0);
    }

    @Test
    void hintUsageReducesMastery() {
        var noHint = MasteryFormula.compute(
                List.of(fact(1, true, false, 60, 50_000L), fact(2, true, false, 60, 50_000L)), NOW, Params.defaults());
        var withHint = MasteryFormula.compute(
                List.of(fact(1, true, true, 60, 50_000L), fact(2, true, true, 60, 50_000L)), NOW, Params.defaults());
        // 21.2 红线：用提示做对 ≠ 独立做对
        assertThat(withHint.hintPenalty()).isEqualTo(0.5);
        assertThat(withHint.mastery()).isLessThan(noHint.mastery());
        assertThat(withHint.mastery()).isCloseTo(noHint.mastery() - 0.15 * 0.5, within(0.02));
    }

    @Test
    void recentDecayWeightsNewerAttemptsMore() {
        var recentWrong = MasteryFormula.compute(
                List.of(fact(60, true, false, null, null), fact(1, false, false, null, null)), NOW, Params.defaults());
        var oldWrong = MasteryFormula.compute(
                List.of(fact(1, true, false, null, null), fact(60, false, false, null, null)), NOW, Params.defaults());
        // 近期错的惩罚重于远期错（半衰期 30 天）
        assertThat(recentWrong.recentAcc()).isLessThan(oldWrong.recentAcc());
        assertThat(recentWrong.mastery()).isLessThan(oldWrong.mastery());
    }

    @Test
    void consecutiveWrongAppliesPenaltyWithFloor() {
        List<AttemptFact> five = new ArrayList<>();
        for (int i = 5; i >= 1; i--) {
            five.add(fact(i, false, false, null, null));
        }
        Result r = MasteryFormula.compute(five, NOW, Params.defaults());
        assertThat(r.consecPen()).isEqualTo(0.5); // 1-0.15×5=0.25 → floor 0.5? 1-0.75=0.25 < 0.5 → 0.5
        List<AttemptFact> two = new ArrayList<>();
        for (int i = 2; i >= 1; i--) {
            two.add(fact(i, false, false, null, null));
        }
        Result r2 = MasteryFormula.compute(two, NOW, Params.defaults());
        assertThat(r2.consecPen()).isEqualTo(0.7); // 1-0.15×2
    }

    @Test
    void memoryDecayOverTime() {
        var fresh = MasteryFormula.compute(List.of(fact(0, true, false, null, null)), NOW, Params.defaults());
        var stale = MasteryFormula.compute(List.of(fact(200, true, false, null, null)), NOW, Params.defaults());
        assertThat(stale.memoryDecay()).isEqualTo(0.3); // exp(-200/45) < 0.3 → floor
        assertThat(fresh.memoryDecay()).isGreaterThan(0.99);
        assertThat(stale.mastery()).isLessThan(fresh.mastery());
    }

    @Test
    void speedScoreCapped() {
        var veryFast = MasteryFormula.compute(List.of(fact(1, true, false, 60, 1_000L)), NOW, Params.defaults());
        assertThat(veryFast.speedScore()).isEqualTo(1.15); // clamp cap
    }

    @Test
    void emptyFactsYieldZeroAndGrades() {
        Result r = MasteryFormula.compute(List.of(), NOW, Params.defaults());
        assertThat(r.mastery()).isZero();
        assertThat(MasteryFormula.grade(0)).isEqualTo("UNTOUCHED");
        assertThat(MasteryFormula.grade(0.35)).isEqualTo("WEAK");
        assertThat(MasteryFormula.grade(0.5)).isEqualTo("FAIR");
        assertThat(MasteryFormula.grade(0.7)).isEqualTo("GOOD");
        assertThat(MasteryFormula.grade(0.9)).isEqualTo("STRONG");
    }
}
