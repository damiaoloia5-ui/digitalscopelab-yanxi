package com.yanxi.question.internal.service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.yanxi.aibridge.internal.service.AiBridgeClient;
import com.yanxi.aibridge.internal.service.AiFlagService;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * AI 辅助域（用户指令 §八，全 Mock 链路；真实 Provider 属 D1-LIVE DEFERRED）：
 * - 学习解释（LEARN_EXPLAIN）：即时返回，不落库（上下文含用户作答，不留存）；
 * - 错因建议（WRONG_REASON_SUGGEST）：即时返回（错题本已有自评标签，AI 仅建议）；
 * - 知识点/考法标注（ANNOTATE_*）：结果只写 candidate（source='AI' + verified=0）；
 * - 解析起草（EXPLANATION_DRAFT）：ai_explanation_draft DRAFT 独立表，永不覆盖人工解析；
 * - 变式题（VARIANT_GENERATE）：origin=AI_VARIANT + variant_of_question_id + Flag 默认关。
 */
@Service
public class AiAssistService {

    private final AiBridgeClient bridge;

    private final AiFlagService flags;

    private final JdbcTemplate jdbc;

    public AiAssistService(AiBridgeClient bridge, AiFlagService flags, JdbcTemplate jdbc) {
        this.bridge = bridge;
        this.flags = flags;
        this.jdbc = jdbc;
    }

    /** 学习解释（做题/错题场景）。kind: WHY_WRONG/WHY_CORRECT/CONCEPT/STEPS。 */
    public Map<String, Object> explain(Long userId, Long questionId, String kind, String userAnswer) {
        requireFeature("AI_EXPLANATION_ENABLED");
        Map<String, Object> ctx = questionContext(questionId);
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("kind", kind == null ? "CONCEPT" : kind);
        vars.put("stem", ctx.get("stem"));
        vars.put("answer", String.valueOf(ctx.get("answer")));
        vars.put("explanation", String.valueOf(ctx.get("explanation")));
        vars.put("userAnswer", userAnswer == null ? "（未作答）" : userAnswer);
        Map<String, Object> out = bridge.task("LEARN_EXPLAIN", vars);
        // 隐私红线：用户作答不落库（ai_call_log 在 worker 侧只记 request_hash）
        return out;
    }

    /** 错因标签建议（错题本入口）。 */
    public Map<String, Object> suggestWrongReason(Long userId, Long questionId, String userAnswer, Long timeSpentMs) {
        requireFeature("AI_EXPLANATION_ENABLED");
        Map<String, Object> ctx = questionContext(questionId);
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("stem", ctx.get("stem"));
        vars.put("userAnswer", userAnswer == null ? "" : userAnswer);
        vars.put("answer", String.valueOf(ctx.get("answer")));
        vars.put("timeSpentMs", timeSpentMs == null ? 0 : timeSpentMs);
        return bridge.task("WRONG_REASON_SUGGEST", vars);
    }

    /** 知识点 AI 初标：candidate 落 qb_question_kp（source='AI'，verified=0——永不到 Verified）。 */
    public Map<String, Object> tagKnowledgePoints(Long operatorId, Long questionId, List<Long> kpCandidateIds) {
        requireFeature("AI_TAGGING_ENABLED");
        Map<String, Object> ctx = questionContext(questionId);
        String kpCandidates = joinNames(jdbc.queryForList(
                "SELECT CONCAT(id, ':', name) FROM tax_knowledge_node WHERE id IN (" + placeholders(kpCandidateIds)
                        + ")",
                String.class,
                kpCandidateIds.toArray()));
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("kpCandidates", kpCandidates);
        vars.put("stem", ctx.get("stem"));
        vars.put("options", String.valueOf(ctx.get("options")));
        Map<String, Object> result = bridge.task("ANNOTATE_KP", vars);
        @SuppressWarnings("unchecked")
        List<String> names = (List<String>)
                ((Map<String, Object>) result.getOrDefault("structured", Map.of())).getOrDefault("kpNames", List.of());
        int inserted = 0;
        for (String name : names) {
            Long nodeId = resolveNodeId(kpCandidateIds, name);
            if (nodeId == null) {
                continue; // AI 名字不在候选内——丢弃（红线：不凭空造节点）
            }
            int n = jdbc.update(
                    "INSERT IGNORE INTO qb_question_kp (question_id, kp_node_id, is_primary, confidence, "
                            + "source, verified, created_at) VALUES (?, ?, 0, ?, 'AI', 0, ?)",
                    questionId,
                    nodeId,
                    0.5,
                    Timestamp.valueOf(LocalDateTime.now()));
            inserted += n;
        }
        Map<String, Object> out = new LinkedHashMap<>(result);
        out.put("candidateRows", inserted);
        out.put("note", "AI 标注仅作为候选（source=AI, verified=0）——人工确认后才可用于训练");
        return out;
    }

    /** 考法 AI 初标：candidate 落 tax_question_pattern_link（source='AI'，verified=0）。 */
    public Map<String, Object> tagPatterns(Long operatorId, Long questionId, List<Long> patternCandidateIds) {
        requireFeature("AI_TAGGING_ENABLED");
        Map<String, Object> ctx = questionContext(questionId);
        String patternCandidates = joinNames(jdbc.queryForList(
                "SELECT CONCAT(id, ':', name) FROM tax_question_pattern WHERE id IN ("
                        + placeholders(patternCandidateIds) + ")",
                String.class,
                patternCandidateIds.toArray()));
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("patternCandidates", patternCandidates);
        vars.put("stem", ctx.get("stem"));
        Map<String, Object> result = bridge.task("ANNOTATE_PATTERN", vars);
        @SuppressWarnings("unchecked")
        List<String> names = (List<String>) ((Map<String, Object>) result.getOrDefault("structured", Map.of()))
                .getOrDefault("patternNames", List.of());
        int inserted = 0;
        for (String name : names) {
            Long pid = resolvePatternId(patternCandidateIds, name);
            if (pid == null) {
                continue;
            }
            int n = jdbc.update(
                    "INSERT IGNORE INTO tax_question_pattern_link (question_id, pattern_id, is_primary, "
                            + "confidence, source, verified, created_at) VALUES (?, ?, 0, ?, 'AI', 0, ?)",
                    questionId,
                    pid,
                    0.5,
                    Timestamp.valueOf(LocalDateTime.now()));
            inserted += n;
        }
        Map<String, Object> out = new LinkedHashMap<>(result);
        out.put("candidateRows", inserted);
        return out;
    }

    /** 解析起草：ai_explanation_draft（DRAFT；人工采纳走既有 revision/审核流，不自动进题目）。 */
    public Map<String, Object> draftExplanation(Long operatorId, Long questionId) {
        requireFeature("AI_TAGGING_ENABLED"); // 内容生产类统一走 TAGGING 开关（解释起草属内容侧）
        Map<String, Object> ctx = questionContext(questionId);
        String kpNames = joinNames(jdbc.queryForList(
                "SELECT n.name FROM qb_question_kp qk JOIN tax_knowledge_node n ON n.id = qk.kp_node_id "
                        + "WHERE qk.question_id = ? AND qk.is_primary = 1",
                String.class,
                questionId));
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("stem", ctx.get("stem"));
        vars.put("answer", String.valueOf(ctx.get("answer")));
        vars.put("kpNames", kpNames.isEmpty() ? "未标注" : kpNames);
        Map<String, Object> result = bridge.task("EXPLANATION_DRAFT", vars);
        Long id = System.nanoTime();
        jdbc.update(
                "INSERT INTO ai_explanation_draft (id, question_id, content, provider, model, is_mock, "
                        + "prompt_version, status, created_by, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)",
                id,
                questionId,
                String.valueOf(result.get("content")),
                String.valueOf(result.get("provider")),
                String.valueOf(result.get("model")),
                Boolean.TRUE.equals(result.get("mock")) ? 1 : 0,
                ((Number) result.getOrDefault("promptVersion", 1)).intValue(),
                operatorId,
                Timestamp.valueOf(LocalDateTime.now()),
                Timestamp.valueOf(LocalDateTime.now()));
        Map<String, Object> out = new LinkedHashMap<>(result);
        out.put("draftId", id);
        out.put("note", "草稿为 DRAFT——人工审核采纳后才可进入题目（永不覆盖人工解析）");
        return out;
    }

    /** 变式题生成（Flag 默认关；origin=AI_VARIANT + variant_of_question_id；Mock 生成的是测试数据）。 */
    public Map<String, Object> generateVariant(Long operatorId, Long questionId) {
        requireFeature("AI_VARIANT_ENABLED");
        Map<String, Object> ctx = questionContext(questionId);
        String kpNames = joinNames(jdbc.queryForList(
                "SELECT n.name FROM qb_question_kp qk JOIN tax_knowledge_node n ON n.id = qk.kp_node_id "
                        + "WHERE qk.question_id = ? AND qk.is_primary = 1",
                String.class,
                questionId));
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("stem", ctx.get("stem"));
        vars.put("answer", String.valueOf(ctx.get("answer")));
        vars.put("kpNames", kpNames.isEmpty() ? "未标注" : kpNames);
        return bridge.task("VARIANT_GENERATE", vars);
        // 变式题入库（DRAFT 状态）在审核流完善后开放——当前返回生成结果供后台预览，不落 qb_question
    }

    /** 成本看板（48.P8：数字与 ai_call_log 汇总一致）。 */
    public Map<String, Object> costDashboard() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(
                "byPurpose",
                jdbc.queryForList(
                        "SELECT purpose, COUNT(*) calls, SUM(in_tokens) in_tokens, SUM(out_tokens) out_tokens, "
                                + "SUM(cost_est_cents) cost_cents, SUM(status = 'CACHE_HIT') cache_hits "
                                + "FROM ai_call_log GROUP BY purpose"));
        out.put("byStatus", jdbc.queryForList("SELECT status, COUNT(*) cnt FROM ai_call_log GROUP BY status"));
        out.put("flags", flags.snapshot());
        return out;
    }

    // ---------- helpers ----------

    private void requireFeature(String flag) {
        if (!flags.isFeatureEnabled(flag)) {
            throw new ApiException(ErrorCode.AI_FEATURE_DISABLED, "AI 功能未启用（Feature Flag 关闭）");
        }
    }

    private Map<String, Object> questionContext(Long questionId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT q.stem_text, c.answer, c.options, c.explanation_blocks FROM qb_question q "
                        + "LEFT JOIN qb_question_content c ON c.question_id = q.id WHERE q.id = ?",
                questionId);
        if (rows.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题目不存在");
        }
        Map<String, Object> r = rows.get(0);
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("stem", r.get("stem_text") == null ? "" : String.valueOf(r.get("stem_text")));
        // 受限上下文（48.P8）：只给答案要点文本，不给结构化答案整包（防泄漏给端侧）
        ctx.put("answer", answerBrief(String.valueOf(r.get("answer"))));
        ctx.put("explanation", r.get("explanation_blocks") == null ? "（无人工解析）" : "（见人工解析）");
        ctx.put("options", r.get("options") == null ? "[]" : String.valueOf(r.get("options")));
        return ctx;
    }

    private static String answerBrief(String answerJson) {
        if (answerJson == null || "null".equals(answerJson)) {
            return "（未设置）";
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(answerJson);
            if (node.has("correctKeys")) {
                return node.get("correctKeys").toString();
            }
            if (node.has("answer")) {
                return node.get("answer").asText();
            }
            return "（结构化答案）";
        } catch (Exception e) {
            return "（结构化答案）";
        }
    }

    private Long resolveNodeId(List<Long> candidates, String aiName) {
        for (Long id : candidates) {
            List<String> names =
                    jdbc.queryForList("SELECT name FROM tax_knowledge_node WHERE id = ?", String.class, id);
            if (!names.isEmpty() && aiName.contains(names.get(0))) {
                return id;
            }
        }
        return null;
    }

    private Long resolvePatternId(List<Long> candidates, String aiName) {
        for (Long id : candidates) {
            List<String> names =
                    jdbc.queryForList("SELECT name FROM tax_question_pattern WHERE id = ?", String.class, id);
            if (!names.isEmpty() && aiName.contains(names.get(0))) {
                return id;
            }
        }
        return null;
    }

    private static String joinNames(List<String> names) {
        return names == null ? "" : String.join("；", names);
    }

    private static String placeholders(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return "SELECT 0 WHERE 1=0"; // 空候选：不产生非法 SQL
        }
        return String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
    }
}
