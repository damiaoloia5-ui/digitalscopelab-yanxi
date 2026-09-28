package com.yanxi.admin.internal.service;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * 运营命令（48.P14）：公告发布/下架、Feature Flag 灰度更新与判定、反馈闭环处理。
 * 全部参数绑定（39.4 红线）。
 */
@Service
public class OpsCommandService {

    private final JdbcTemplate jdbc;

    public OpsCommandService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 发布公告（参数绑定；hours=null 长期有效）。 */
    @Transactional
    public Map<String, Object> createAnnouncement(
            Long operatorId, String title, String body, String level, String audience, Integer hours) {
        if (title == null || title.isBlank() || body == null || body.isBlank()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "标题与内容不能为空");
        }
        var ends = hours == null
                ? null
                : java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().plusHours(hours));
        jdbc.update(
                "INSERT INTO op_announcement "
                        + "(title, body, level, audience, starts_at, ends_at, published, created_by, created_at) "
                        + "VALUES (?, ?, ?, ?, NOW(3), ?, 1, ?, NOW(3))",
                title,
                body,
                level == null ? "INFO" : level,
                audience == null ? "ALL" : audience,
                ends,
                operatorId);
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return Map.of("announcementId", id == null ? 0L : id, "published", true);
    }

    @Transactional
    public Map<String, Object> unpublishAnnouncement(Long id) {
        int n = jdbc.update("UPDATE op_announcement SET published = 0 WHERE id = ?", id);
        if (n == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND, "公告不存在");
        }
        return Map.of("unpublished", true);
    }

    /** Flag 列表（ai.flag.* / feature.*）。 */
    public List<Map<String, Object>> listFlags() {
        return jdbc.queryForList(
                "SELECT cfg_key, cfg_value, rule_type, rule_value, description, updated_at FROM op_config "
                        + "WHERE cfg_key LIKE 'ai.flag.%' OR cfg_key LIKE 'feature.%' ORDER BY cfg_key");
    }

    /** 更新 flag（含灰度规则：SIMPLE / USER_WHITELIST=id,... / USER_PERCENT=20）。 */
    @Transactional
    public Map<String, Object> updateFlag(Long operatorId, String key, boolean enabled, String ruleValue) {
        if (key == null || !key.matches("(ai\\.flag|feature)\\.[A-Za-z0-9_.-]+")) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "flag 键非法");
        }
        String ruleType = ruleTypeOf(ruleValue);
        jdbc.update(
                "INSERT INTO op_config "
                        + "(cfg_key, cfg_value, rule_type, rule_value, description, updated_at, updated_by) "
                        + "VALUES (?, ?, ?, ?, 'P14 flag 管理', NOW(3), ?) AS new "
                        + "ON DUPLICATE KEY UPDATE cfg_value = new.cfg_value, rule_type = new.rule_type, "
                        + "rule_value = new.rule_value, updated_at = NOW(3), updated_by = new.updated_by",
                key,
                enabled ? "1" : "0",
                ruleType,
                ruleValue,
                operatorId);
        return Map.of("key", key, "enabled", enabled, "ruleType", ruleType);
    }

    private static String ruleTypeOf(String ruleValue) {
        if (ruleValue == null || ruleValue.isBlank()) {
            return "SIMPLE";
        }
        return ruleValue.toUpperCase().startsWith("PERCENT=") ? "USER_PERCENT" : "USER_WHITELIST";
    }

    /** 灰度判定：SIMPLE=值；USER_WHITELIST=id 命中；USER_PERCENT=hash(uid)%100&lt;p。 */
    public boolean flagEnabledFor(String key, Long userId) {
        List<Map<String, Object>> rows =
                jdbc.queryForList("SELECT cfg_value, rule_type, rule_value FROM op_config WHERE cfg_key = ?", key);
        if (rows.isEmpty() || !"1".equals(String.valueOf(rows.get(0).get("cfg_value")))) {
            return false;
        }
        String ruleType = String.valueOf(rows.get(0).get("rule_type"));
        Object rv = rows.get(0).get("rule_value");
        String ruleValue = rv == null ? "" : String.valueOf(rv);
        if ("USER_WHITELIST".equals(ruleType)) {
            return ruleValue.contains(String.valueOf(userId));
        }
        if ("USER_PERCENT".equals(ruleType) && ruleValue.startsWith("PERCENT=")) {
            try {
                int percent = Integer.parseInt(ruleValue.substring(8).trim());
                return Math.floorMod(userId.hashCode(), 100) < percent;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    /** 反馈闭环（26.3：处理→RESOLVED）。 */
    @Transactional
    public Map<String, Object> resolveFeedback(Long operatorId, Long feedbackId, String resolution) {
        int n = jdbc.update(
                "UPDATE op_feedback SET status = 'RESOLVED', resolution = ?, resolved_by = ?, resolved_at = NOW(3) "
                        + "WHERE id = ? AND status <> 'RESOLVED'",
                resolution,
                operatorId,
                feedbackId);
        if (n == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND, "反馈不存在或已处理");
        }
        return Map.of("feedbackId", feedbackId, "resolved", true);
    }

    /** 反馈列表（status 可选过滤，参数绑定）。 */
    public List<Map<String, Object>> listFeedback(String status, long page, long size) {
        if (status == null || status.isBlank()) {
            return jdbc.queryForList(
                    "SELECT id, user_id, kind, content, question_id, status, created_at FROM op_feedback "
                            + "ORDER BY created_at DESC LIMIT ?, ?",
                    (page - 1) * size,
                    size);
        }
        return jdbc.queryForList(
                "SELECT id, user_id, kind, content, question_id, status, created_at FROM op_feedback "
                        + "WHERE status = ? ORDER BY created_at DESC LIMIT ?, ?",
                status,
                (page - 1) * size,
                size);
    }
}
