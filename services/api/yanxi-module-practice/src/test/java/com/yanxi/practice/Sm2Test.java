package com.yanxi.practice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import com.yanxi.practice.internal.service.Sm2;
import com.yanxi.practice.internal.service.Sm2.State;
import com.yanxi.practice.internal.service.Sm2.Update;

/**
 * SM-2 金集单测（Phase6 DoD：梯度 1/3/7/14/30 复现、掌握、回归、EF 下限、非法输入）。
 * 全部分支：新错题 / q&lt;3 回归 / q=3 最小通过 / 连续 q≥4 掌握 / 已掌握再错回归 / EF 衰减下限。
 */
class Sm2Test {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 1, 1, 9, 0);

    @Test
    void newWrongQuestionStartsAtIntervalOne() {
        Update u = Sm2.review(1, null, T0);
        assertThat(u.state().interval()).isEqualTo(1);
        assertThat(u.state().repetitions()).isZero();
        assertThat(u.state().ef()).isEqualTo(2.50);
        assertThat(u.state().mastered()).isFalse();
        assertThat(u.nextReviewAt()).isEqualTo(T0.plusDays(1));
        assertThat(u.regressed()).isFalse();
    }

    @Test
    void qualityLadderReproducesOneThreeSevenFourteenThirty() {
        // 连续 q=4（独立做对）：EF 稳定 2.5 → 梯度 1,3,7,14,30（计划书 20.3 DoD）
        State s = null;
        int[] expected = {1, 3, 7, 14, 30};
        for (int i = 0; i < expected.length; i++) {
            Update u = Sm2.review(4, s, T0);
            assertThat(u.state().interval()).as("第 %d 次复习间隔", i + 1).isEqualTo(expected[i]);
            s = u.state();
        }
        assertThat(s.repetitions()).isEqualTo(5);
        assertThat(s.ef()).isEqualTo(2.50);
    }

    @Test
    void consecutiveQualityFourReachesMasteredOnThird() {
        State s = null;
        for (int i = 0; i < 3; i++) {
            s = Sm2.review(4, s, T0).state();
        }
        assertThat(s.mastered()).as("连续 3 次 q=4 应掌握").isTrue();
        // q=3（提示对）不满足掌握条件
        State s2 = null;
        for (int i = 0; i < 3; i++) {
            s2 = Sm2.review(3, s2, T0).state();
        }
        assertThat(s2.mastered()).as("q=3 不得进入 MASTERED").isFalse();
    }

    @Test
    void masteredThenWrongRegressesToUnmastered() {
        State s = null;
        for (int i = 0; i < 3; i++) {
            s = Sm2.review(5, s, T0).state();
        }
        assertThat(s.mastered()).isTrue();
        Update u = Sm2.review(1, s, T0);
        assertThat(u.regressed()).isTrue();
        assertThat(u.state().mastered()).isFalse();
        assertThat(u.state().repetitions()).isZero();
        assertThat(u.state().interval()).isEqualTo(1);
        assertThat(u.nextReviewAt()).isEqualTo(T0.plusDays(1));
    }

    @Test
    void qualityBelowThreeAlwaysResets() {
        State s = new State(2.5, 14, 4, false);
        Update u = Sm2.review(2, s, T0);
        assertThat(u.state().repetitions()).isZero();
        assertThat(u.state().interval()).isEqualTo(1);
        assertThat(u.regressed()).isFalse();
    }

    @Test
    void efDecaysWithLowQualityAndHasFloor() {
        // q=3 每次 EF-0.14；从 2.5 连续 9 次后触底 1.3
        State s = null;
        for (int i = 0; i < 9; i++) {
            s = Sm2.review(3, s, T0).state();
        }
        assertThat(s.ef()).isEqualTo(1.30);
        // 已在底 → 不再下降
        State floored = new State(1.3, 3, 2, false);
        State after = Sm2.review(3, floored, T0).state();
        assertThat(after.ef()).isEqualTo(1.30);
    }

    @Test
    void qualityFiveRaisesEfAndAccelerates() {
        Update first = Sm2.review(5, new State(2.5, 3, 2, false), T0);
        assertThat(first.state().ef()).isEqualTo(2.60);
        // interval = 3 * 2.6 = 7.8 → 吸附 7
        assertThat(first.state().interval()).isEqualTo(7);
    }

    @Test
    void intervalSnapsToLadderAndSaturatesAt120() {
        State s = new State(2.5, 120, 10, true);
        // 已掌握且 q≥4：interval = 120*2.5 = 300 → 吸附封顶 120
        Update u = Sm2.review(4, s, T0);
        assertThat(u.state().interval()).isEqualTo(120);
        assertThat(Sm2.snap(2)).isEqualTo(1);
        assertThat(Sm2.snap(100)).isEqualTo(120);
        assertThat(Sm2.snap(0)).isEqualTo(1);
    }

    @Test
    void invalidQualityRejected() {
        assertThatThrownBy(() -> Sm2.review(-1, null, T0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Sm2.review(6, null, T0)).isInstanceOf(IllegalArgumentException.class);
    }
}
