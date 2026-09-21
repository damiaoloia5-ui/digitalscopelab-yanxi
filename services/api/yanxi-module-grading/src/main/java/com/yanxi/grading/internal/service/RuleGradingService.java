package com.yanxi.grading.internal.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import com.yanxi.grading.api.GradingApi;

/**
 * 规则评分 v1（计划书 22 章 P3 范围 + 指令 §10）：
 * - 单选：userAnswer(key) ∈ correctKeys → CORRECT；
 * - 多选：集合完全一致 CORRECT，子集 PARTIAL（按比例给分），其余 WRONG；
 * - 判断（TRUE_FALSE 走 correctKeys 单值）；
 * - 填空：exact match + accepted 别名（忽略首尾空白；大小写不敏感可配）；
 * - 主观：UNGRADED（0 分，P9 AI/人工）。
 * 评分输入一律为"映射回原始 key 后"的答案（19.3 执行防线）。
 */
@Service
public class RuleGradingService implements GradingApi {

    @Override
    public GradeResult grade(
            String gradingRoute, Map<String, Object> answerSchema, Object userAnswer, BigDecimal maxScore) {
        BigDecimal max = maxScore == null ? BigDecimal.ONE : maxScore;
        if (gradingRoute == null || gradingRoute.isBlank()) {
            return ungraded(max, "缺少判分路线");
        }
        return switch (gradingRoute) {
            case "RULE_CHOICE" -> gradeChoice(answerSchema, userAnswer, max);
            case "RULE_BLANK" -> gradeBlank(answerSchema, userAnswer, max);
            default -> ungraded(max, "主观题 P9 批改（当前不自动评分）");
        };
    }

    @Override
    public Map<String, GradeResult> gradeBatch(List<BatchItem> items) {
        Map<String, GradeResult> out = new LinkedHashMap<>();
        for (BatchItem item : items) {
            out.put(item.key(), grade(item.gradingRoute(), item.answerSchema(), item.userAnswer(), item.maxScore()));
        }
        return out;
    }

    private GradeResult gradeChoice(Map<String, Object> schema, Object userAnswer, BigDecimal max) {
        Set<String> correct = stringSet(schema == null ? null : schema.get("correctKeys"));
        if (correct.isEmpty()) {
            return ungraded(max, "题目缺少 correctKeys（数据缺陷，应被质量门禁拦下）");
        }
        Set<String> user = stringSet(userAnswer);
        if (user.isEmpty()) {
            return new GradeResult("WRONG", BigDecimal.ZERO, max, Map.of("reason", "未作答"));
        }
        if (user.equals(correct)) {
            return new GradeResult("CORRECT", max, max, Map.of("user", user, "correct", correct));
        }
        // 多选部分正确：用户答案 ⊂ 正确集合 → 按比例给分（P3 基础规则；P9 可升级）
        if (correct.containsAll(user)) {
            BigDecimal ratio = BigDecimal.valueOf(user.size())
                    .divide(BigDecimal.valueOf(correct.size()), 4, java.math.RoundingMode.HALF_UP);
            BigDecimal score = max.multiply(ratio).setScale(1, java.math.RoundingMode.DOWN);
            return new GradeResult("PARTIAL", score, max, Map.of("user", user, "correct", correct));
        }
        return new GradeResult("WRONG", BigDecimal.ZERO, max, Map.of("user", user, "correct", correct));
    }

    private GradeResult gradeBlank(Map<String, Object> schema, Object userAnswer, BigDecimal max) {
        Object exact = schema == null ? null : schema.get("answer");
        List<String> accepted = stringList(schema == null ? null : schema.get("accepted"));
        String user = userAnswer == null ? "" : String.valueOf(userAnswer).trim();
        if (user.isEmpty()) {
            return new GradeResult("WRONG", BigDecimal.ZERO, max, Map.of("reason", "未作答"));
        }
        boolean caseSensitive = Boolean.TRUE.equals(schema.get("caseSensitive"));
        boolean hit =
                matches(exact, user, caseSensitive) || accepted.stream().anyMatch(a -> matches(a, user, caseSensitive));
        return hit
                ? new GradeResult("CORRECT", max, max, Map.of("matched", user))
                : new GradeResult(
                        "WRONG", BigDecimal.ZERO, max, Map.of("user", user, "expected", String.valueOf(exact)));
    }

    private static boolean matches(Object expected, String user, boolean caseSensitive) {
        if (expected == null) {
            return false;
        }
        String e = String.valueOf(expected).trim();
        return caseSensitive ? e.equals(user) : e.equalsIgnoreCase(user);
    }

    private static GradeResult ungraded(BigDecimal max, String reason) {
        return new GradeResult("UNGRADED", BigDecimal.ZERO, max, Map.of("reason", reason));
    }

    private static Set<String> stringSet(Object value) {
        Set<String> out = new HashSet<>();
        if (value instanceof Iterable<?> it) {
            for (Object o : it) {
                if (o != null && !String.valueOf(o).isBlank()) {
                    out.add(String.valueOf(o));
                }
            }
        } else if (value != null && !String.valueOf(value).isBlank()) {
            out.add(String.valueOf(value));
        }
        return out;
    }

    private static List<String> stringList(Object value) {
        List<String> out = new ArrayList<>();
        if (value instanceof Iterable<?> it) {
            for (Object o : it) {
                if (o != null) {
                    out.add(String.valueOf(o));
                }
            }
        }
        return out;
    }
}
