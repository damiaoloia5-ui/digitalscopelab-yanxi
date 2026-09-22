package com.yanxi.grading;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import com.yanxi.grading.internal.service.BlankJudgeService;
import com.yanxi.grading.internal.service.BlankNormalizer;

/**
 * 填空三级判定金集（计划书 22.7 + 48.P9 验收：L3 命中前两层路径零 AI 调用——账本断言）。
 * L1 规则逐条：全半角/大小写/空白/中文数字/单位同义/千分位/百分号/数值容差/分数；
 * L2 别名命中；L3：Flag 关→保守 WRONG 零调用；开→Mock verdict/置信门控→INDETERMINATE。
 */
class BlankJudgeTest {

    private final BlankJudgeService judge = new BlankJudgeService(null, null);

    @Test
    void l1NormalizationRules() {
        // 全半角 + 首尾空白 + 连续空格
        assertThat(BlankNormalizer.matches("x=1", "ｘ＝１")).isTrue();
        assertThat(BlankNormalizer.matches("a b", "  a   b ")).isTrue();
        // 英文大小写
        assertThat(BlankNormalizer.matches("TCP", "tcp")).isTrue();
        // 中文数字 ↔ 阿拉伯
        assertThat(BlankNormalizer.matches("12", "十二")).isTrue();
        // 单位同义（数值型）
        assertThat(BlankNormalizer.matches("3m", "3米")).isTrue();
        assertThat(BlankNormalizer.matches("2.5kg", "2.5千克")).isTrue();
        // 千分位
        assertThat(BlankNormalizer.matches("1234567", "1,234,567")).isTrue();
        // 百分号归一（数值语义）
        assertThat(BlankNormalizer.matches("0.5", "50%")).isTrue();
        // 数值容差 1e-9
        assertThat(BlankNormalizer.matches("0.3333333333", "0.3333333333333333"))
                .isTrue();
        // 简单分数
        assertThat(BlankNormalizer.matches("0.75", "3/4")).isTrue();
        // 不匹配
        assertThat(BlankNormalizer.matches("TCP", "UDP")).isFalse();
        assertThat(BlankNormalizer.matches("1", "2")).isFalse();
    }

    @Test
    void l1HitNeverCallsAi() {
        long before = judge.aiCallCount();
        assertThat(judge.judge("0.5", null, "50%").result()).isEqualTo("CORRECT");
        assertThat(judge.judge("十二", null, "12").layer()).isEqualTo(1);
        assertThat(judge.aiCallCount()).as("L1 命中路径零 AI 调用").isEqualTo(before);
    }

    @Test
    void l2AliasHit() {
        long before = judge.aiCallCount();
        // L1 失败（别名 ≠ 数值形态），L2 命中
        var out = judge.judge("Transmission Control Protocol", List.of("传输控制协议", "tcp 协议"), "TCP 协议");
        assertThat(out.result()).isEqualTo("CORRECT");
        assertThat(out.layer()).isEqualTo(2);
        assertThat(judge.aiCallCount()).as("L2 命中路径零 AI 调用").isEqualTo(before);
    }

    @Test
    void l3DisabledYieldsConservativeWrong() {
        // Flag 未启用（bridge/flags 为 null）→ 保守 WRONG（不调用 AI）
        var out = judge.judge("sqrt(2)", null, "√2");
        assertThat(out.result()).isEqualTo("WRONG");
        assertThat(judge.aiCallCount()).isZero();
    }

    @Test
    void normalizeProducesStableAliasForm() {
        assertThat(BlankNormalizer.normalize("  ＴＣＰ　协议 ")).isEqualTo("tcp 协议");
        assertThat(BlankNormalizer.normalize("1,234")).isEqualTo("1234");
    }
}
