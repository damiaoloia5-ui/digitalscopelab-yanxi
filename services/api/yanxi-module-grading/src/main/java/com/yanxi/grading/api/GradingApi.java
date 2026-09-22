package com.yanxi.grading.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Grading 模块对外 API：规则评分（P3）与未来批改能力。
 * P3：单选/多选/判断规则判分 + 填空 exact/accepted match；
 * 主观题返回 UNGRADED（P9 预留 AI/人工，模型字段已备）。
 */
public interface GradingApi {

    /** 规则评分结果。 */
    record GradeResult(String result, BigDecimal score, BigDecimal maxScore, Map<String, Object> detail) {}

    /**
     * 对一道题执行规则评分。
     *
     * @param gradingRoute 题型判分路线（RULE_CHOICE / RULE_BLANK / RULE_SUBJECTIVE）
     * @param answerSchema 题型 answer_schema（correctKeys/accepted 等）
     * @param userAnswer   用户答案（已映射回原始选项 key）
     * @param maxScore     该题满分
     */
    GradeResult grade(String gradingRoute, Map<String, Object> answerSchema, Object userAnswer, BigDecimal maxScore);

    /** 批量评分（交卷统一判分用）。 */
    Map<String, GradeResult> gradeBatch(List<BatchItem> items);

    /**
     * P9：主观题批改触发（Rubric Mock 引擎：无 rubric→NEEDS_RUBRIC；低置信→人工复核；
     * Flag 关→PENDING_MANUAL）。幂等：重复触发按最新 rubric 重判。
     *
     * @param attemptId gr_attempt.id
     * @return 状态与（若出分）总分
     */
    Map<String, Object> gradeSubjective(Long attemptId);

    record BatchItem(
            String key,
            String gradingRoute,
            Map<String, Object> answerSchema,
            Object userAnswer,
            BigDecimal maxScore) {}
}
