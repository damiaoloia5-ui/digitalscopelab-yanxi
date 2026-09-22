package com.yanxi.grading.internal.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.grading.internal.service.HintService;
import com.yanxi.grading.internal.service.SubjectiveGradingService;

/**
 * P9 用户侧 GRADING 端点（36.2）+ 管理侧复核：
 * attempts 详情（评分点反馈）/ appeal / confirm-transcription / hint；
 * admin：manual-grade / 复核队列与裁决。
 */
@RestController
@RequestMapping("/api/v1")
public class GradingController {

    private final SubjectiveGradingService subjective;

    private final HintService hints;

    private final JdbcTemplate jdbc;

    public GradingController(SubjectiveGradingService subjective, HintService hints, JdbcTemplate jdbc) {
        this.subjective = subjective;
        this.hints = hints;
        this.jdbc = jdbc;
    }

    @GetMapping("/attempts/{id}")
    public Result<Map<String, Object>> detail(Authentication auth, @PathVariable Long id) {
        return Result.ok(subjective.attemptDetail(operator(auth), id));
    }

    @PostMapping("/attempts/{id}/appeal")
    public Result<Map<String, Object>> appeal(
            Authentication auth, @PathVariable Long id, @RequestBody Map<String, String> body) {
        return Result.ok(subjective.appeal(operator(auth), id, body.getOrDefault("reason", "")));
    }

    /** 拍照转写确认（22.1：OCR 错误不冤枉用户——确认后才按文本提交）。 */
    @PostMapping("/attempts/{id}/confirm-transcription")
    public Result<Map<String, Object>> confirmTranscription(
            Authentication auth, @PathVariable Long id, @RequestBody Map<String, String> body) {
        Long userId = operator(auth);
        String confirmed = body.get("text");
        if (confirmed == null || confirmed.isBlank()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "确认文本不能为空");
        }
        int n = jdbc.update(
                "UPDATE gr_attempt SET answer = ?, transcription_confirmed = 1, updated_at = NOW(3) "
                        + "WHERE id = ? AND user_id = ?",
                confirmed,
                id,
                userId);
        if (n == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND, "作答不存在");
        }
        return Result.ok(Map.of("attemptId", id, "confirmed", true));
    }

    @PostMapping("/questions/{questionId}/hint")
    public Result<Map<String, Object>> hint(
            Authentication auth, @PathVariable Long questionId, @RequestBody Map<String, Object> body) {
        int level = ((Number) body.getOrDefault("level", 1)).intValue();
        Long attemptId = body.get("attemptId") == null ? null : Long.valueOf(String.valueOf(body.get("attemptId")));
        return Result.ok(hints.getHint(operator(auth), questionId, level, attemptId));
    }

    // ---------- admin ----------

    @PostMapping("/admin/attempts/{id}/manual-grade")
    public Result<Map<String, Object>> manualGrade(
            Authentication auth, @PathVariable Long id, @RequestBody Map<String, Object> body) {
        BigDecimal total = new BigDecimal(String.valueOf(body.get("total")));
        return Result.ok(subjective.manualGrade(operator(auth), id, total, (String) body.get("note")));
    }

    @PostMapping("/admin/attempts/{id}/ai-grade")
    public Result<Map<String, Object>> aiGrade(Authentication auth, @PathVariable Long id) {
        operator(auth);
        return Result.ok(subjective.gradeSubjective(id));
    }

    @GetMapping("/admin/reviews")
    public Result<List<Map<String, Object>>> reviews(
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(jdbc.queryForList(
                "SELECT r.id, r.attempt_id, r.question_id, r.user_id, r.reason, r.ai_confidence, r.ai_total, "
                        + "r.status, r.created_at, a.answer FROM gr_subjective_review r "
                        + "LEFT JOIN gr_attempt a ON a.id = r.attempt_id "
                        + "WHERE r.status = ? ORDER BY r.created_at LIMIT ?, ?",
                status,
                (page - 1) * size,
                size));
    }

    @PostMapping("/admin/reviews/{id}/resolve")
    public Result<Map<String, Object>> resolve(
            Authentication auth, @PathVariable Long id, @RequestBody Map<String, Object> body) {
        BigDecimal total = new BigDecimal(String.valueOf(body.get("total")));
        return Result.ok(subjective.resolveReview(operator(auth), id, total, (String) body.get("note")));
    }

    private static Long operator(Authentication auth) {
        Object principal = auth.getPrincipal();
        if (principal instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.valueOf(String.valueOf(principal));
        } catch (NumberFormatException e) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "无法识别操作者");
        }
    }
}
