package com.yanxi.admin.internal.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 运营报表（48.P14 / 26.3）：Dashboard 聚合 + 题库健康报表 + 公告查询。
 * 全部只读、参数绑定；聚合 SQL 为静态常量（无用户输入拼接）。
 */
@Service
public class OpsReportService {

    private final JdbcTemplate jdbc;

    public OpsReportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Dashboard（用户/训练/AI 成本/积压/告警聚合）。 */
    public Map<String, Object> dashboard(String audience) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(
                "users",
                jdbc.queryForMap("SELECT COUNT(*) total, SUM(created_at >= DATE_SUB(NOW(3), INTERVAL 1 DAY)) new_today "
                        + "FROM sys_user"));
        out.put(
                "training",
                jdbc.queryForMap("SELECT COUNT(*) attempts_today, COALESCE(SUM(result = 'CORRECT'), 0) correct_today "
                        + "FROM gr_attempt WHERE created_at >= DATE_SUB(NOW(3), INTERVAL 1 DAY)"));
        out.put(
                "aiCost",
                jdbc.queryForMap("SELECT COUNT(*) calls, COALESCE(SUM(cost_est_cents), 0) cost_cents FROM ai_call_log "
                        + "WHERE created_at >= DATE_SUB(NOW(3), INTERVAL 1 DAY)"));
        Map<String, Long> backlog = new LinkedHashMap<>();
        backlog.put("reviewPending", countOrZero("SELECT COUNT(*) FROM ai_review_task WHERE status = 'PENDING'"));
        backlog.put(
                "subjectiveReview", countOrZero("SELECT COUNT(*) FROM gr_subjective_review WHERE status = 'PENDING'"));
        backlog.put("formulaSuspect", countOrZero("SELECT COUNT(*) FROM qb_formula WHERE status = 'SUSPECT'"));
        backlog.put(
                "pipelineStuck",
                countOrZero("SELECT COUNT(*) FROM ai_pipeline_stage WHERE status = 'RUNNING' "
                        + "AND updated_at < DATE_SUB(NOW(3), INTERVAL 2 HOUR)"));
        out.put("backlog", backlog);
        out.put(
                "alerts",
                jdbc.queryForList(
                        "SELECT kind, detail, severity, status, created_at FROM op_alert WHERE status = 'OPEN' "
                                + "ORDER BY created_at DESC LIMIT 20"));
        out.put("announcements", activeAnnouncements(audience));
        return out;
    }

    /** 生效中公告（audience 参数绑定）。 */
    public List<Map<String, Object>> activeAnnouncements(String audience) {
        return jdbc.queryForList(
                "SELECT id, title, body, level, starts_at, ends_at FROM op_announcement "
                        + "WHERE published = 1 AND starts_at <= NOW(3) "
                        + "AND (ends_at IS NULL OR ends_at > NOW(3)) "
                        + "AND (audience = 'ALL' OR audience = ?) ORDER BY starts_at DESC LIMIT 10",
                audience == null ? "ALL" : audience);
    }

    /** 题库健康报表（覆盖率/标注/考法/公式治理/管线门禁 7 天分布）。 */
    public Map<String, Object> questionHealth() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(
                "totals",
                jdbc.queryForMap("SELECT COUNT(*) total, SUM(publish_status = 'PUBLISHED') published, "
                        + "SUM(kp_primary_id IS NOT NULL) kp_annotated, "
                        + "SUM(verification_status = 'HUMAN_VERIFIED') human_verified FROM qb_question"));
        out.put(
                "patternCoverage",
                jdbc.queryForMap("SELECT COUNT(DISTINCT question_id) linked_questions, "
                        + "COALESCE(SUM(source = 'AI' AND verified = 0), 0) ai_unverified "
                        + "FROM tax_question_pattern_link"));
        out.put("formulaGov", jdbc.queryForList("SELECT status, COUNT(*) cnt FROM qb_formula GROUP BY status"));
        out.put(
                "gateStats",
                jdbc.queryForList("SELECT stage_code, status, COUNT(*) cnt FROM ai_pipeline_stage "
                        + "WHERE created_at >= DATE_SUB(NOW(3), INTERVAL 7 DAY) GROUP BY stage_code, status"));
        return out;
    }

    private long countOrZero(String sql) {
        try {
            Long v = jdbc.queryForObject(sql, Long.class);
            return v == null ? 0 : v;
        } catch (Exception e) {
            return 0;
        }
    }
}
