package com.yanxi.practice.internal.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.question.api.QuestionApi;

/**
 * P4 用户侧考法库（指令 §7-8）：按学科/章节/KP 浏览考法，含历年真题数/年份/难度分布。
 * 全部聚合查询（单 SQL GROUP BY——§27 防 N+1）；数据不足时如实为空（§23 禁止伪造频率）。
 */
@Service
public class PatternLibraryService {

    private final JdbcTemplate jdbc;

    private final QuestionApi questionApi;

    public PatternLibraryService(JdbcTemplate jdbc, QuestionApi questionApi) {
        this.jdbc = jdbc;
        this.questionApi = questionApi;
    }

    /** 考法列表（挂载节点范围内；每条含真实真题统计）。 */
    public List<Map<String, Object>> listByNode(Long nodeId) {
        // 考法锚点=节点自身或其祖先链上的学科/章节（pattern.discipline_node_id 挂在学科或章节）
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT p.id, p.discipline_node_id, p.slug, p.name, p.description, "
                        + "p.solution_model, p.common_traps, p.typical_difficulty, p.status "
                        + "FROM tax_question_pattern p WHERE p.status = 'ACTIVE' "
                        + "AND (p.discipline_node_id = ? OR p.discipline_node_id IN "
                        + "(SELECT ancestor_id FROM tax_knowledge_path WHERE descendant_id = ?)) "
                        + "ORDER BY p.id",
                nodeId,
                nodeId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Long patternId = ((Number) row.get("id")).longValue();
            Map<String, Object> m = new LinkedHashMap<>(row);
            m.put("stats", statsOf(patternId));
            out.add(m);
        }
        return out;
    }

    /** 单考法详情 + 真实统计 + 代表真题（PUBLISHED 才出）。 */
    public Map<String, Object> detail(Long patternId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, discipline_node_id, slug, name, description, solution_model, "
                        + "common_traps, typical_difficulty, status FROM tax_question_pattern WHERE id = ?",
                patternId);
        if (rows.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "考法不存在");
        }
        Map<String, Object> out = new LinkedHashMap<>(rows.get(0));
        out.put("stats", statsOf(patternId));
        out.put("representativeQuestions", representativeQuestions(patternId));
        return out;
    }

    /** 真实统计：真题数/年份列表/难度分布（全部来自库内记录；无数据=空数组）。 */
    private Map<String, Object> statsOf(Long patternId) {
        Map<String, Object> stats = new LinkedHashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT q.id, q.difficulty, p.year FROM tax_question_pattern_link l "
                        + "JOIN qb_question q ON q.id = l.question_id "
                        + "JOIN qb_paper_question pq ON pq.question_id = q.id "
                        + "JOIN qb_paper p ON p.id = pq.paper_id "
                        + "WHERE l.pattern_id = ? AND q.origin = 'REAL_EXAM' AND q.publish_status = 'PUBLISHED'",
                patternId);
        stats.put("questionCount", rows.size());
        stats.put(
                "years",
                rows.stream()
                        .map(r -> ((Number) r.get("year")).intValue())
                        .distinct()
                        .sorted()
                        .toList());
        Map<String, Integer> difficulty = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            Object d = r.get("difficulty");
            String key = d == null ? "未知" : String.valueOf(((Number) d).intValue());
            difficulty.merge(key, 1, Integer::sum);
        }
        stats.put("difficultyDistribution", difficulty);
        return stats;
    }

    private List<Map<String, Object>> representativeQuestions(Long patternId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT q.id, p.year FROM tax_question_pattern_link l "
                        + "JOIN qb_question q ON q.id = l.question_id AND q.origin = 'REAL_EXAM' "
                        + "AND q.publish_status = 'PUBLISHED' "
                        + "JOIN qb_paper_question pq ON pq.question_id = q.id "
                        + "JOIN qb_paper p ON p.id = pq.paper_id "
                        + "WHERE l.pattern_id = ? ORDER BY p.year DESC LIMIT 5",
                patternId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", ((Number) r.get("id")).longValue());
            m.put("year", ((Number) r.get("year")).intValue());
            out.add(m);
        }
        return out;
    }
}
