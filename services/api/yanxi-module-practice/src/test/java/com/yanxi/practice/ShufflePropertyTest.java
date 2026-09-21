package com.yanxi.practice;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import com.yanxi.practice.internal.service.OptionPermutation;
import com.yanxi.practice.internal.service.ShuffleSafety;

/**
 * 洗牌属性测试（指令 §11/§31，计划书 44.5）：
 * 四选项全部 24 种排列穷举——正确答案映射 / 用户答案映射 / 多选映射 / 解析 Ref 重排。
 * 破坏性用例：答案 C + 置换 C→A——用户选显示 A 仍判正确；解析 Ref "C" 显示 "A"。
 */
class ShufflePropertyTest {

    private static final List<String> KEYS = List.of("A", "B", "C", "D");

    /** 生成 n 元素全部排列（Heap 算法）。 */
    static List<List<String>> allPermutations(List<String> elements) {
        List<List<String>> out = new ArrayList<>();
        permute(new ArrayList<>(elements), elements.size(), out);
        return out;
    }

    private static void permute(List<String> arr, int n, List<List<String>> out) {
        if (n == 1) {
            out.add(new ArrayList<>(arr));
            return;
        }
        for (int i = 0; i < n; i++) {
            permute(arr, n - 1, out);
            if (n % 2 == 0) {
                java.util.Collections.swap(arr, i, n - 1);
            } else {
                java.util.Collections.swap(arr, 0, n - 1);
            }
        }
    }

    @Test
    void twentyFourPermutationsPreserveCorrectAnswerSemantics() {
        String correctOriginal = "C";
        int checked = 0;
        for (List<String> perm : allPermutations(KEYS)) {
            // 正确答案的显示位
            int displayPos = OptionPermutation.displayPositionOf(perm, correctOriginal);
            String displayLabel = OptionPermutation.displayLabelOf(perm, correctOriginal);
            assertThat(displayPos).isBetween(1, 4);
            assertThat(displayLabel).matches("[ABCD]");
            // 用户按显示位提交 → 映射回原始 key 必须等于正确答案
            Object mapped = OptionPermutation.mapAnswerToOriginal(perm, displayLabel);
            assertThat(mapped).isEqualTo(correctOriginal);
            checked++;
        }
        assertThat(checked).isEqualTo(24);
    }

    @Test
    void multipleChoiceMappingAcrossAllPermutations() {
        List<String> correctSet = List.of("A", "C");
        for (List<String> perm : allPermutations(KEYS)) {
            // 用户按显示位提交多选
            List<String> displayAnswers = correctSet.stream()
                    .map(k -> OptionPermutation.displayLabelOf(perm, k))
                    .toList();
            Object mapped = OptionPermutation.mapAnswerToOriginal(perm, displayAnswers);
            assertThat((List<String>) mapped).containsExactlyInAnyOrder(correctSet.toArray(new String[0]));
        }
    }

    @Test
    void explanationRefRemappedToDisplayLabel() {
        // 破坏性用例（§31）：答案 C，置换 C→第1位（显示 A）
        List<String> perm = List.of("C", "A", "D", "B"); // 显示1=C 显示2=A 显示3=D 显示4=B
        List<Map<String, Object>> blocks = List.of(
                Map.of("type", "text", "text", "正确答案为"),
                Map.of("type", "OPTION_REF", "ref", "OPTION_REF", "key", "C"),
                Map.of("type", "text", "text", "所述内容"));
        List<Map<String, Object>> remapped = OptionPermutation.remapExplanationRefs(blocks, perm);
        // original C 在显示位 1 → 显示字母 A
        assertThat(remapped.get(1).get("displayLabel")).isEqualTo("A");
        // 原 key 保留（可追溯）
        assertThat(remapped.get(1).get("key")).isEqualTo("C");
    }

    @Test
    void nullPermutationIsIdentity() {
        assertThat(OptionPermutation.mapAnswerToOriginal(null, "B")).isEqualTo("B");
        assertThat(OptionPermutation.displayLabelOf(null, "D")).isEqualTo("D");
        assertThat(OptionPermutation.parse(null)).isNull();
        assertThat(OptionPermutation.parse("{\"display\":[\"B\",\"A\"]}")).containsExactly("B", "A");
    }

    @Test
    void jsonRoundTripParseToJson() {
        List<String> perm = List.of("D", "C", "B", "A");
        String json = OptionPermutation.toJson(perm);
        assertThat(OptionPermutation.parse(json)).containsExactly("D", "C", "B", "A");
    }

    // ---------- ShuffleSafety 分级 ----------

    @Test
    void safetyClassifierForbidsHighRiskPatterns() {
        // 以上都正确
        assertThat(ShuffleSafety.classify("下列正确的是", List.of("甲", "以上都正确"), null, true)
                        .level())
                .isEqualTo(ShuffleSafety.Level.FORBIDDEN);
        // 从大到小排列
        assertThat(ShuffleSafety.classify("按从大到小排列", List.of("1", "2", "3", "4"), null, true)
                        .level())
                .isEqualTo(ShuffleSafety.Level.FORBIDDEN);
        // 选项间引用
        assertThat(ShuffleSafety.classify("判断", List.of("A 和 B 均正确", "x", "y", "z"), null, true)
                        .level())
                .isEqualTo(ShuffleSafety.Level.FORBIDDEN);
        // 解析裸字母引用
        assertThat(ShuffleSafety.classify("普通题干", List.of("甲", "乙", "丙", "丁"), "正确答案为 C", true)
                        .level())
                .isEqualTo(ShuffleSafety.Level.FORBIDDEN);
        // 未人工确认
        assertThat(ShuffleSafety.classify("普通", List.of("a", "b"), null, false).level())
                .isEqualTo(ShuffleSafety.Level.FORBIDDEN);
        // 选项数不足
        assertThat(ShuffleSafety.classify("普通", List.of("a"), null, true).level())
                .isEqualTo(ShuffleSafety.Level.FORBIDDEN);
    }

    @Test
    void safetyClassifierAllowsSafeQuestion() {
        var v = ShuffleSafety.classify("已知函数满足条件，则", List.of("甲", "乙", "丙", "丁"), "由条件得甲成立", true);
        assertThat(v.level()).isEqualTo(ShuffleSafety.Level.SAFE);
    }

    @Test
    void buildPermutationNullForForbidden() {
        List<String> keys = new ArrayList<>(KEYS);
        // FORBIDDEN（危险模式）→ null
        assertThat(ShuffleSafety.buildPermutation(1L, keys, "按顺序排列", List.of("1", "2", "3", "4"), null, true, null))
                .isNull();
        // shuffleRule FORBIDDEN → null
        assertThat(ShuffleSafety.buildPermutation(
                        1L,
                        new ArrayList<>(KEYS),
                        "普通",
                        List.of("甲", "乙", "丙", "丁"),
                        null,
                        true,
                        Map.of("mode", "FORBIDDEN")))
                .isNull();
        // SAFE + 同 seed → 同置换（可复现）
        List<String> p1 = ShuffleSafety.buildPermutation(
                42L, new ArrayList<>(KEYS), "普通", List.of("甲", "乙", "丙", "丁"), null, true, null);
        List<String> p2 = ShuffleSafety.buildPermutation(
                42L, new ArrayList<>(KEYS), "普通", List.of("甲", "乙", "丙", "丁"), null, true, null);
        assertThat(p1).isNotNull().containsExactlyElementsOf(p2);
        // 同 seed 同输入 = 确定性；是 KEYS 的排列
        assertThat(p1).containsExactlyInAnyOrderElementsOf(KEYS);
    }
}
