package com.yanxi.admin.internal.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * 内容运营（RP-4 · 总指令 §四/五）：批量审核效率 + 覆盖 Dashboard。
 * 红线：不降低 HUMAN_VERIFIED 标准——批量操作只作用于「低风险字段/元数据」，
 * 内容approve仍走 P2 审核链（ai_review_task）；发布门禁（G2418/G2419 等）不绕过。
 */
@Service
public class ContentOpsService {

    private final JdbcTemplate jdbc;

    public ContentOpsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- 覆盖 Dashboard（年份✅⚠❌ / 学科 / QT / KP / Pattern） ----------

    /** 年份覆盖：按方案列出各年原卷题量/已审核/PUBLISHED/缺口（不伪造——以卷结构实际数据为准）。 */
    public List<Map<String, Object>> coverageByYear(Long schemeId) {
        String schemeFilter = schemeId == null ? "" : " AND p.scheme_id = " + schemeId;
        return jdbc.queryForList("SELECT p.year, COUNT(DISTINCT p.id) papers, COUNT(pq.question_id) questions, "
                + "COALESCE(SUM(q.verification_status = 'HUMAN_VERIFIED'), 0) human_verified, "
                + "COALESCE(SUM(q.publish_status = 'PUBLISHED'), 0) published "
                + "FROM qb_paper p "
                + "LEFT JOIN qb_paper_question pq ON pq.paper_id = p.id "
                + "LEFT JOIN qb_question q ON q.id = pq.question_id "
                + "WHERE 1=1" + schemeFilter + " GROUP BY p.year ORDER BY p.year DESC");
    }

    /** 学科覆盖：KP 树节点维度（题量/已审核/PUBLISHED）。 */
    public List<Map<String, Object>> coverageByDiscipline() {
        return jdbc.queryForList("SELECT n.id node_id, n.name, n.node_type, "
                + "COUNT(DISTINCT q.id) questions, "
                + "COALESCE(SUM(q.verification_status = 'HUMAN_VERIFIED'), 0) human_verified, "
                + "COALESCE(SUM(q.publish_status = 'PUBLISHED'), 0) published "
                + "FROM tax_knowledge_node n "
                + "JOIN qb_question_kp k ON k.kp_node_id = n.id "
                + "LEFT JOIN qb_question q ON q.id = k.question_id "
                + "GROUP BY n.id, n.name, n.node_type ORDER BY questions DESC LIMIT 100");
    }

    /** 题型覆盖。 */
    public List<Map<String, Object>> coverageByType() {
        return jdbc.queryForList("SELECT t.code, t.name, COUNT(q.id) questions, "
                + "COALESCE(SUM(q.verification_status = 'HUMAN_VERIFIED'), 0) human_verified, "
                + "COALESCE(SUM(q.publish_status = 'PUBLISHED'), 0) published "
                + "FROM tax_question_type t LEFT JOIN qb_question q ON q.question_type_id = t.id "
                + "GROUP BY t.code, t.name ORDER BY questions DESC");
    }

    /** 审核队列概览（状态/冲突/公式待裁决——RP-4 汇总卡）。 */
    public Map<String, Object> reviewOverview() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(
                "byStatus",
                jdbc.queryForList("SELECT verification_status, publish_status, COUNT(*) cnt FROM qb_question "
                        + "GROUP BY verification_status, publish_status"));
        out.put(
                "answerConflicts",
                jdbc.queryForList(
                        "SELECT type AS kind, COUNT(*) cnt FROM ai_review_task WHERE type LIKE '%CONFLICT%' GROUP BY type"));
        out.put("formulaPending", jdbc.queryForList("SELECT status, COUNT(*) cnt FROM qb_formula GROUP BY status"));
        out.put(
                "patternAiUnverified",
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM tax_question_pattern_link WHERE source = 'AI' AND verified = 0",
                        Long.class));
        return out;
    }

    // ---------- 批量低风险操作（元数据——不碰 verification/publish 状态） ----------

    /** 批量绑定主 KP（仅元数据；AI 建议路径已有——此为人工确认后的落库）。 */
    @Transactional
    public Map<String, Object> batchAssignKp(Long operatorId, List<Long> questionIds, Long kpNodeId) {
        validateQuestions(questionIds);
        if (kpNodeId == null
                || jdbc.queryForObject("SELECT COUNT(*) FROM tax_knowledge_node WHERE id = ?", Long.class, kpNodeId)
                        == 0) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "知识点不存在");
        }
        int n = 0;
        for (Long qid : questionIds) {
            // 主 KP 唯一：先清旧主再立新
            jdbc.update("UPDATE qb_question_kp SET is_primary = 0 WHERE question_id = ? AND is_primary = 1", qid);
            n += jdbc.update(
                    "INSERT INTO qb_question_kp (question_id, kp_node_id, is_primary, confidence, source, verified, "
                            + "created_at) VALUES (?, ?, 1, 1.0, 'HUMAN', 1, NOW(3)) AS new "
                            + "ON DUPLICATE KEY UPDATE is_primary = 1, verified = 1, source = 'HUMAN'",
                    qid,
                    kpNodeId);
            jdbc.update("UPDATE qb_question SET kp_primary_id = ? WHERE id = ?", kpNodeId, qid);
        }
        audit(operatorId, "BATCH_ASSIGN_KP", questionIds.toString(), "kp=" + kpNodeId);
        return Map.of("updated", n);
    }

    /** 批量绑定 Pattern（人工确认；主 Pattern 唯一降级旧主）。 */
    @Transactional
    public Map<String, Object> batchAssignPattern(Long operatorId, List<Long> questionIds, Long patternId) {
        validateQuestions(questionIds);
        if (patternId == null
                || jdbc.queryForObject("SELECT COUNT(*) FROM tax_question_pattern WHERE id = ?", Long.class, patternId)
                        == 0) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "考法不存在");
        }
        int n = 0;
        for (Long qid : questionIds) {
            jdbc.update(
                    "UPDATE tax_question_pattern_link SET is_primary = 0 WHERE question_id = ? AND is_primary = 1",
                    qid);
            n += jdbc.update(
                    "INSERT INTO tax_question_pattern_link (question_id, pattern_id, is_primary, confidence, "
                            + "source, verified, created_at) VALUES (?, ?, 1, 1.0, 'HUMAN', 1, NOW(3)) AS new "
                            + "ON DUPLICATE KEY UPDATE is_primary = 1, verified = 1, source = 'HUMAN'",
                    qid,
                    patternId);
        }
        audit(operatorId, "BATCH_ASSIGN_PATTERN", questionIds.toString(), "pattern=" + patternId);
        return Map.of("updated", n);
    }

    /** 待审核队列（下一题流：按卷顺序返回待审题 + 原图/候选上下文）。 */
    public Map<String, Object> reviewQueueNext(Long paperId, long offset) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT q.id, p.year, pq.sort_order, q.verification_status, q.publish_status, "
                        + "q.stem_text, q.source_page, q.source_bbox "
                        + "FROM qb_paper_question pq "
                        + "JOIN qb_question q ON q.id = pq.question_id "
                        + "JOIN qb_paper p ON p.id = pq.paper_id "
                        + "WHERE pq.paper_id = ? ORDER BY pq.sort_order LIMIT ?, 1",
                paperId,
                offset);
        Map<String, Object> out = new LinkedHashMap<>();
        if (rows.isEmpty()) {
            out.put("done", true);
            return out;
        }
        Map<String, Object> q = new LinkedHashMap<>(rows.get(0));
        q.put(
                "options",
                jdbc.queryForList(
                        "SELECT JSON_UNQUOTE(JSON_EXTRACT(options, '$')) FROM qb_question_content WHERE question_id = ?",
                        String.class,
                        rows.get(0).get("id")));
        q.put(
                "answer",
                jdbc.query(
                        "SELECT COALESCE(CAST(answer AS CHAR), '{}') FROM qb_question_content WHERE question_id = ?",
                        rs -> rs.next() ? rs.getString(1) : "{}",
                        rows.get(0).get("id")));
        q.put(
                "formulaCandidates",
                jdbc.queryForList(
                        "SELECT id, latex, status FROM qb_formula WHERE question_id = ?",
                        rows.get(0).get("id")));
        out.put("question", q);
        out.put("done", false);
        return out;
    }

    private void validateQuestions(List<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty() || questionIds.size() > 200) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "题目列表为空或超过 200 上限");
        }
    }

    private void audit(Long operatorId, String action, String target, String detail) {
        jdbc.update(
                "INSERT INTO op_admin_audit_log (id, operator_id, action, entity_type, entity_id, reason, created_at) "
                        + "VALUES (?, ?, ?, 'BATCH', ?, ?, NOW(3))",
                System.nanoTime(),
                operatorId,
                action,
                target,
                detail);
    }
}
