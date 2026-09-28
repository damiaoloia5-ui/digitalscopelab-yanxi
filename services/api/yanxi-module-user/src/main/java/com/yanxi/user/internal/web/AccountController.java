package com.yanxi.user.internal.web;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;

/**
 * 账户自助（RP-6 · 39.7 Release Gate 项 + 总指令 §二十法务工程入口）：
 * - GET /account/export：本人全部数据导出（JSON——作答/错题/画像/收藏；最小化外不含口令哈希）
 * - POST /account/deactivate：账号注销（逻辑删除+敏感字段清除；保留脱敏统计）
 * - 隐私政策/用户协议为静态入口页（文本 DEFERRED——用户法务提供后填充，不 AI 生成冒充）。
 */
@RestController
@RequestMapping("/api/v1/account")
public class AccountController {

    private final JdbcTemplate jdbc;

    public AccountController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportData(Authentication auth) {
        Long userId = operator(auth);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("exportedAt", String.valueOf(LocalDateTime.now()));
        out.put(
                "user",
                jdbc.queryForMap(
                        "SELECT id, email, nickname, role, status, created_at FROM sys_user WHERE id = ?", userId));
        out.put(
                "attempts",
                jdbc.queryForList(
                        "SELECT question_id, result, score_awarded, max_score, time_spent_ms, hint_used_count, created_at "
                                + "FROM gr_attempt WHERE user_id = ? ORDER BY created_at",
                        userId));
        out.put(
                "wrongbook",
                jdbc.queryForList(
                        "SELECT question_id, wrong_count, error_types, status, sm_interval, sm_repetitions, first_wrong_at "
                                + "FROM wb_entry WHERE user_id = ?",
                        userId));
        out.put(
                "mastery",
                jdbc.queryForList(
                        "SELECT kp_node_id, mastery_display, sample_count, correct_count FROM pf_kp_mastery "
                                + "WHERE user_id = ?",
                        userId));
        out.put(
                "dailyStats",
                jdbc.queryForList(
                        "SELECT stat_date, questions_count, correct_count, study_ms FROM pf_daily_stat WHERE user_id = ?",
                        userId));
        out.put(
                "favorites",
                jdbc.queryForList(
                        "SELECT question_id, group_name, created_at FROM sys_user_favorite WHERE user_id = ? "
                                + "AND deleted_at IS NULL",
                        userId));
        out.put(
                "devices",
                jdbc.queryForList(
                        "SELECT platform, device_name, last_seen_at FROM sys_user_device WHERE user_id = ?", userId));
        try {
            byte[] body = new com.fasterxml.jackson.databind.ObjectMapper()
                    .writerWithDefaultPrettyPrinter()
                    .writeValueAsBytes(out);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=yanxi-account-export.json")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "导出序列化失败");
        }
    }

    @PostMapping("/deactivate")
    public Result<Map<String, Object>> deactivate(Authentication auth, jakarta.servlet.http.HttpServletRequest req) {
        Long userId = operator(auth);
        // 二次确认：请求头 X-Confirm: DELETE-ACCOUNT（防误触）
        if (!"DELETE-ACCOUNT".equals(req.getHeader("X-Confirm"))) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "请确认注销（X-Confirm: DELETE-ACCOUNT）");
        }
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        // 逻辑删除 + 敏感字段清除（39.7：保留脱敏统计——行不物理删，email/nickname 打码）
        jdbc.update(
                "UPDATE sys_user SET status = 'DEACTIVATED', email = CONCAT('deleted+', id, '@yanxi.invalid'), "
                        + "nickname = CONCAT('已注销用户', id), updated_at = ? WHERE id = ?",
                now,
                userId);
        // 全端下线
        jdbc.update(
                "UPDATE sys_refresh_token SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL", now, userId);
        return Result.ok(Map.of("deactivated", true, "note", "账号已注销（数据已脱敏保留用于统计）"));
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
