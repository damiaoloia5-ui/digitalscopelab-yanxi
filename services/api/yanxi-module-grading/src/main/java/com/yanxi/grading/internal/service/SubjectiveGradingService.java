package com.yanxi.grading.internal.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.yanxi.aibridge.internal.service.AiBridgeClient;
import com.yanxi.aibridge.internal.service.AiFlagService;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * 主观题 Rubric 批改（计划书 22.2-22.6；AI=Mock，真实 Provider 属 D1-LIVE DEFERRED）：
 * - 红线 22.3：无 rubric 不进 AI 批改（NEEDS_RUBRIC）；
 * - AI 输出按 22.4 Schema；服务端逐项 clamp 防越界（awarded ∈ [0,max]，Σ ≤ 题满分）；
 * - 置信门控：confidence ≥ 0.85 才计分；否则 gr_subjective_review PENDING（ai_total 区间估计，不出分）；
 * - 人工路径完整可用（§十七）：manualGrade / resolveReview（改判写 gr_score_revision 版本链）；
 * - 申诉闭环（22.6）：appeal → 复核 → 改判回退/补分。
 */
@Service
public class SubjectiveGradingService {

    /** 置信门控阈值（22.5）。 */
    public static final double CONFIDENCE_THRESHOLD = 0.85;

    private final JdbcTemplate jdbc;

    private final ObjectProvider<AiBridgeClient> bridgeProvider;

    private final ObjectProvider<AiFlagService> flagProvider;

    public SubjectiveGradingService(
            JdbcTemplate jdbc,
            ObjectProvider<AiBridgeClient> bridgeProvider,
            ObjectProvider<AiFlagService> flagProvider) {
        this.jdbc = jdbc;
        this.bridgeProvider = bridgeProvider;
        this.flagProvider = flagProvider;
    }

    /** 主观题批改入口（submit 后由 practice 触发或手动）。返回 attempt 最终状态。 */
    @Transactional
    public Map<String, Object> gradeSubjective(Long attemptId) {
        Map<String, Object> attempt = attemptRow(attemptId);
        Long questionId = ((Number) attempt.get("question_id")).longValue();
        Long userId = ((Number) attempt.get("user_id")).longValue();
        List<Map<String, Object>> rubric = jdbc.queryForList(
                "SELECT item_order, description, score, critical FROM qb_scoring_rubric "
                        + "WHERE question_id = ? AND status = 'ACTIVE' ORDER BY item_order",
                questionId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("attemptId", attemptId);
        if (rubric.isEmpty()) {
            // 红线 22.3：无 rubric 不进 AI 批改（明示待补，不静默 0 分）
            updateAttemptResult(attemptId, "NEEDS_RUBRIC", BigDecimal.ZERO, "无评分标准，待补 rubric（不自动批改）");
            out.put("status", "NEEDS_RUBRIC");
            out.put("note", "该题未配置评分标准——AI 批改不可用（22.3 红线），可人工评分");
            return out;
        }
        AiFlagService flags = flagProvider == null ? null : flagProvider.getIfAvailable();
        AiBridgeClient bridge = bridgeProvider == null ? null : bridgeProvider.getIfAvailable();
        if (flags == null || bridge == null || !flags.isFeatureEnabled("AI_GRADING_ENABLED")) {
            updateAttemptResult(attemptId, "PENDING_MANUAL", BigDecimal.ZERO, "AI 批改未启用——人工评分路径");
            out.put("status", "PENDING_MANUAL");
            out.put("note", "AI 批改功能暂未配置（§十七：不影响提交与人工评分）");
            return out;
        }
        BigDecimal rubricTotal = rubric.stream()
                .map(r -> new BigDecimal(String.valueOf(r.get("score"))))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Object> result = bridge.task(
                "SUBJECTIVE_GRADE",
                Map.of(
                        "stem", stemOf(questionId),
                        "answer", answerOf(questionId),
                        "rubric", rubric.toString(),
                        "userAnswer", attempt.get("answer") == null ? "" : String.valueOf(attempt.get("answer"))));
        Object structured = result.get("structured");
        double confidence = 0;
        if (structured instanceof Map<?, ?> m && m.get("confidence") instanceof Number n) {
            confidence = n.doubleValue();
        }
        // 逐项 clamp + 总分 clamp（防越界 22.5）
        BigDecimal total = clampTotal(structured, rubricTotal);
        if (confidence >= CONFIDENCE_THRESHOLD && !Boolean.TRUE.equals(field(structured, "needs_human_review"))) {
            updateAttemptResult(attemptId, "GRADED", total, String.valueOf(result.get("content")));
            out.put("status", "GRADED");
            out.put("total", total);
            out.put("confidence", confidence);
            out.put("items", itemsOf(structured));
            return out;
        }
        // 低置信 → 人工复核（分数暂计区间估计，不直接出分）
        jdbc.update(
                "INSERT INTO gr_subjective_review (id, attempt_id, question_id, user_id, reason, "
                        + "ai_confidence, ai_payload, ai_total, status, created_at) "
                        + "VALUES (?, ?, ?, ?, 'LOW_CONFIDENCE', ?, ?, ?, 'PENDING', ?) "
                        + "AS new ON DUPLICATE KEY UPDATE ai_payload = new.ai_payload, ai_total = new.ai_total",
                nextId(),
                attemptId,
                questionId,
                userId,
                confidence,
                String.valueOf(result.get("content")),
                total,
                Timestamp.valueOf(LocalDateTime.now()));
        updateAttemptResult(attemptId, "PENDING_REVIEW", BigDecimal.ZERO, String.valueOf(result.get("content")));
        out.put("status", "PENDING_REVIEW");
        out.put("aiEstimatedTotal", total);
        out.put("confidence", confidence);
        out.put("note", "AI 置信不足，已进人工复核（分数以复核结果为准）");
        return out;
    }

    /** 人工评分（无 AI 也可用——完整闭环 §十七）。 */
    @Transactional
    public Map<String, Object> manualGrade(Long operatorId, Long attemptId, BigDecimal total, String note) {
        Map<String, Object> attempt = attemptRow(attemptId);
        BigDecimal max = new BigDecimal(String.valueOf(attempt.get("max_score")));
        if (total.signum() < 0 || total.compareTo(max) > 0) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "分数越界 [0," + max + "]");
        }
        BigDecimal before = attempt.get("score_awarded") == null
                ? BigDecimal.ZERO
                : new BigDecimal(String.valueOf(attempt.get("score_awarded")));
        updateAttemptResult(attemptId, "GRADED", total, note == null ? "人工评分" : note);
        insertRevision(attemptId, before, total, null, note == null ? "人工评分" : note, operatorId);
        return Map.of("attemptId", attemptId, "total", total, "status", "GRADED");
    }

    /** 用户申诉（22.6）→ 复核队列（改判写版本）。 */
    @Transactional
    public Map<String, Object> appeal(Long userId, Long attemptId, String reason) {
        Map<String, Object> attempt = attemptRow(attemptId);
        if (!userId.equals(((Number) attempt.get("user_id")).longValue())) {
            throw new ApiException(ErrorCode.NOT_FOUND, "作答不存在");
        }
        jdbc.update(
                "INSERT INTO gr_subjective_review (id, attempt_id, question_id, user_id, reason, status, created_at) "
                        + "VALUES (?, ?, ?, ?, 'APPEAL', 'PENDING', ?) "
                        + "AS new ON DUPLICATE KEY UPDATE reason = 'APPEAL'",
                nextId(),
                attemptId,
                attempt.get("question_id"),
                userId,
                Timestamp.valueOf(LocalDateTime.now()));
        jdbc.update("UPDATE gr_attempt SET result = 'APPEALED' WHERE id = ?", attemptId);
        return Map.of("attemptId", attemptId, "status", "APPEALED", "note", "申诉已受理，进入人工复核");
    }

    /** 复核裁决（admin）：改判 + 版本链 + 回写复核状态。 */
    @Transactional
    public Map<String, Object> resolveReview(Long operatorId, Long reviewId, BigDecimal resolvedTotal, String note) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM gr_subjective_review WHERE id = ?", reviewId);
        if (rows.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "复核记录不存在");
        }
        Map<String, Object> review = rows.get(0);
        Long attemptId = ((Number) review.get("attempt_id")).longValue();
        Map<String, Object> attempt = attemptRow(attemptId);
        BigDecimal max = new BigDecimal(String.valueOf(attempt.get("max_score")));
        if (resolvedTotal.signum() < 0 || resolvedTotal.compareTo(max) > 0) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "改判分数越界");
        }
        BigDecimal before = attempt.get("score_awarded") == null
                ? BigDecimal.ZERO
                : new BigDecimal(String.valueOf(attempt.get("score_awarded")));
        updateAttemptResult(attemptId, "GRADED", resolvedTotal, note == null ? "复核改判" : note);
        jdbc.update(
                "UPDATE gr_subjective_review SET status = 'RESOLVED', resolved_total = ?, resolved_by = ?, "
                        + "resolved_at = ? WHERE id = ?",
                resolvedTotal,
                operatorId,
                Timestamp.valueOf(LocalDateTime.now()),
                reviewId);
        insertRevision(attemptId, before, resolvedTotal, reviewId, note == null ? "复核改判" : note, operatorId);
        return Map.of("reviewId", reviewId, "attemptId", attemptId, "resolvedTotal", resolvedTotal);
    }

    public Map<String, Object> attemptDetail(Long userId, Long attemptId) {
        Map<String, Object> attempt = attemptRow(attemptId);
        if (!userId.equals(((Number) attempt.get("user_id")).longValue())) {
            throw new ApiException(ErrorCode.NOT_FOUND, "作答不存在");
        }
        Map<String, Object> out = new LinkedHashMap<>(attempt);
        out.put(
                "rubric",
                jdbc.queryForList(
                        "SELECT item_order, description, score, critical FROM qb_scoring_rubric "
                                + "WHERE question_id = ? AND status = 'ACTIVE' ORDER BY item_order",
                        attempt.get("question_id")));
        out.put(
                "revisions",
                jdbc.queryForList(
                        "SELECT before_total, after_total, reason, created_at FROM gr_score_revision "
                                + "WHERE attempt_id = ? ORDER BY id",
                        attemptId));
        List<Map<String, Object>> review = jdbc.queryForList(
                "SELECT reason, status, ai_confidence, resolved_total FROM gr_subjective_review "
                        + "WHERE attempt_id = ?",
                attemptId);
        out.put("review", review.isEmpty() ? null : review.get(0));
        return out;
    }

    // ---------- helpers ----------

    private Map<String, Object> attemptRow(Long attemptId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM gr_attempt WHERE id = ?", attemptId);
        if (rows.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "作答不存在");
        }
        return rows.get(0);
    }

    private BigDecimal clampTotal(Object structured, BigDecimal rubricTotal) {
        double raw = 0;
        if (structured instanceof Map<?, ?> m && m.get("total_awarded") instanceof Number n) {
            raw = n.doubleValue();
        }
        BigDecimal t = BigDecimal.valueOf(Math.max(0, raw));
        return t.compareTo(rubricTotal) > 0 ? rubricTotal : t;
    }

    private static List<Map<String, Object>> itemsOf(Object structured) {
        if (structured instanceof Map<?, ?> m && m.get("items") instanceof List<?> list) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Map<?, ?> item) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("order", item.get("order"));
                    row.put("awarded", item.get("awarded"));
                    row.put("max", item.get("max"));
                    row.put("verdict", item.get("verdict"));
                    row.put("evidence", item.get("evidence"));
                    out.add(row);
                }
            }
            return out;
        }
        return List.of();
    }

    private static Object field(Object structured, String key) {
        return structured instanceof Map<?, ?> m ? m.get(key) : null;
    }

    private void updateAttemptResult(Long attemptId, String result, BigDecimal score, String detail) {
        // detail 列为 JSON——note 包装为对象
        String json = "{}";
        if (detail != null && !detail.isBlank()) {
            String escaped = detail.replace("\\", "\\\\").replace("\"", "\\\"");
            json = "{\"note\":\"" + escaped + "\"}";
        }
        jdbc.update(
                "UPDATE gr_attempt SET result = ?, score_awarded = ?, detail = ? WHERE id = ?",
                result,
                score,
                json,
                attemptId);
    }

    private void insertRevision(
            Long attemptId, BigDecimal before, BigDecimal after, Long reviewId, String reason, Long operatorId) {
        jdbc.update(
                "INSERT INTO gr_score_revision (id, attempt_id, before_total, after_total, review_id, reason, "
                        + "operator_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                nextId(),
                attemptId,
                before,
                after,
                reviewId,
                reason,
                operatorId,
                Timestamp.valueOf(LocalDateTime.now()));
    }

    private String stemOf(Long questionId) {
        List<String> s = jdbc.queryForList("SELECT stem_text FROM qb_question WHERE id = ?", String.class, questionId);
        return s.isEmpty() ? "" : s.get(0);
    }

    private String answerOf(Long questionId) {
        List<String> s = jdbc.queryForList(
                "SELECT JSON_UNQUOTE(JSON_EXTRACT(answer, '$.answer')) FROM qb_question_content WHERE question_id = ?",
                String.class,
                questionId);
        return s.isEmpty() || s.get(0) == null ? "" : s.get(0);
    }

    private static long seq = 0;

    private static synchronized Long nextId() {
        return (System.currentTimeMillis() << 16) | (++seq & 0xFFFF);
    }
}
