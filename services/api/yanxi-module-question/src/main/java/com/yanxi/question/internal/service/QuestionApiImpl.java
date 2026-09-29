package com.yanxi.question.internal.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.question.api.QuestionApi;
import com.yanxi.question.internal.entity.Question;
import com.yanxi.question.internal.entity.QuestionContent;
import com.yanxi.question.internal.mapper.QuestionContentMapper;
import com.yanxi.question.internal.mapper.QuestionMapper;

/** QuestionApi 实现：供 ingest 审核流跨模块调用（模块边界唯一入口）。 */
@Service
public class QuestionApiImpl implements QuestionApi {

    /** 审核可编辑白名单（content 部分单独处理；original_* 只读）。 */
    private static final Set<String> EDITABLE_FIELDS = Set.of(
            "questionTypeId", "difficulty", "kpPrimaryId", "sourcePage", "sourceBbox", "stemText", "expectedSeconds");

    private static final Set<String> VERIFICATION_STATUSES = Set.of("RAW", "PARSED", "AI_CHECKED", "HUMAN_VERIFIED");

    private static final Set<String> PUBLISH_STATUSES = Set.of("DRAFT", "PUBLISHED", "ARCHIVED", "BLOCKED");

    private final QuestionMapper questionMapper;

    private final QuestionContentMapper contentMapper;

    private final ObjectMapper objectMapper;

    private final com.yanxi.question.internal.service.PaperAdminService paperAdminService;

    private final com.yanxi.question.internal.mapper.QuestionPatternLinkMapper patternLinkMapper;

    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public QuestionApiImpl(
            QuestionMapper questionMapper,
            QuestionContentMapper contentMapper,
            ObjectMapper objectMapper,
            com.yanxi.question.internal.service.PaperAdminService paperAdminService,
            com.yanxi.question.internal.mapper.QuestionPatternLinkMapper patternLinkMapper,
            org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.questionMapper = questionMapper;
        this.contentMapper = contentMapper;
        this.objectMapper = objectMapper;
        this.paperAdminService = paperAdminService;
        this.patternLinkMapper = patternLinkMapper;
        this.jdbc = jdbc;
    }

    @Override
    public Map<String, Object> getForReview(Long questionId) {
        Question q = require(questionId);
        QuestionContent c = contentMapper.selectById(questionId);
        Map<String, Object> out = coreMap(q);
        out.put("content_blocks", plain(readJson(c == null ? null : c.getContentBlocks())));
        out.put("options", plain(readJson(c == null ? null : c.getOptions())));
        out.put("answer", plain(readJson(c == null ? null : c.getAnswer())));
        out.put("original_content", q.getOriginalContent());
        return out;
    }

    /** JsonNode 直接进响应会被 Jackson3 按 bean 序列化成元数据 —— 转回普通集合。 */
    private Object plain(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            return objectMapper.convertValue(node, Object.class);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    @Transactional
    public Map<String, Object> applyReviewEdit(Long questionId, Map<String, Object> edits) {
        Question q = require(questionId);
        for (Map.Entry<String, Object> e : edits.entrySet()) {
            String field = e.getKey();
            switch (field) {
                case "contentBlocks" -> updateContent(questionId, "content_blocks", e.getValue());
                case "options" -> updateContent(questionId, "options", e.getValue());
                case "answer" -> updateContent(questionId, "answer", e.getValue());
                default -> {
                    if (!EDITABLE_FIELDS.contains(field)) {
                        throw new ApiException(ErrorCode.BAD_REQUEST, "审核编辑不允许字段：" + field);
                    }
                    applyMainField(q, field, e.getValue());
                }
            }
        }
        questionMapper.updateById(q);
        return coreMap(q);
    }

    @Override
    @Transactional
    public void setVerificationStatus(Long questionId, String status) {
        if (!VERIFICATION_STATUSES.contains(status)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法 verification_status：" + status);
        }
        Question q = require(questionId);
        q.setVerificationStatus(status);
        questionMapper.updateById(q);
    }

    @Override
    @Transactional
    public void setPublishStatus(Long questionId, String status) {
        if (!PUBLISH_STATUSES.contains(status)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法 publish_status：" + status);
        }
        Question q = require(questionId);
        q.setPublishStatus(status);
        questionMapper.updateById(q);
    }

    @Override
    public Map<String, Object> getCore(Long questionId) {
        return coreMap(require(questionId));
    }

    @Override
    public List<Map<String, Object>> listByAsset(Long sourceAssetId) {
        List<Question> list = questionMapper.selectList(Wrappers.<Question>lambdaQuery()
                .eq(Question::getSourceAssetId, sourceAssetId)
                .orderByAsc(Question::getId));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Question q : list) {
            out.add(coreMap(q));
        }
        return out;
    }

    @Override
    public List<Map<String, Object>> getPracticeData(List<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return List.of();
        }
        // 用户侧红线（16.5）：仅 REAL_EXAM + PUBLISHED 可进入训练
        List<Question> questions = questionMapper.selectList(Wrappers.<Question>lambdaQuery()
                .in(Question::getId, questionIds)
                .eq(Question::getOrigin, "REAL_EXAM")
                .eq(Question::getPublishStatus, "PUBLISHED"));
        Map<Long, Integer> order = new java.util.HashMap<>();
        for (int i = 0; i < questionIds.size(); i++) {
            order.put(questionIds.get(i), i);
        }
        questions.sort(java.util.Comparator.comparingInt(q -> order.getOrDefault(q.getId(), Integer.MAX_VALUE)));
        List<Map<String, Object>> out = new ArrayList<>();
        // P7（15.4）：SUSPECT/FAILED 公式 → latex 块注入 fallbackFormulaId（前端内嵌原图）
        Map<Long, Map<String, Long>> fallbacks =
                formulaFallbacks(questions.stream().map(Question::getId).toList());
        for (Question q : questions) {
            QuestionContent c = contentMapper.selectById(q.getId());
            Map<String, Object> m = coreMap(q);
            Map<String, Long> fb = fallbacks.getOrDefault(q.getId(), Map.of());
            m.put("contentBlocks", withFormulaFallback(plain(readJson(c == null ? null : c.getContentBlocks())), fb));
            m.put("options", withFormulaFallback(plain(readJson(c == null ? null : c.getOptions())), fb));
            m.put("answer", plain(readJson(c == null ? null : c.getAnswer())));
            m.put("optionShuffleAllowed", q.getOptionShuffleAllowed());
            m.put("shuffleRule", plain(readJson(q.getShuffleRule())));
            m.put(
                    "explanationBlocks",
                    withFormulaFallback(plain(readJson(c == null ? null : c.getExplanationBlocks())), fb));
            out.add(m);
        }
        return out;
    }

    @Override
    public Map<String, Object> getPaperStructure(Long paperId) {
        var detail = paperAdminService.detail(paperId);
        if (detail == null) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("paperId", paperId);
        out.put("sections", detail.sections());
        // record → Map（跨模块 JSON 语义，消费端不强转 record 类型）
        List<Map<String, Object>> links = new ArrayList<>();
        for (var l : detail.questions()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.linkId());
            m.put("questionId", l.questionId());
            m.put("sectionId", l.sectionId());
            m.put("sortOrder", l.sortOrder());
            m.put("score", l.score());
            m.put("subScoreSum", l.subScoreSum());
            links.add(m);
        }
        out.put("questions", links);
        out.put("totalScore", detail.totalScore());
        return out;
    }

    @Override
    public List<Long> visiblePracticeIds(Long questionTypeId, Long kpNodeId, Long schemeId, int limit) {
        var wrapper = Wrappers.<Question>lambdaQuery()
                .select(Question::getId)
                .eq(Question::getOrigin, "REAL_EXAM")
                .eq(Question::getPublishStatus, "PUBLISHED")
                .eq(questionTypeId != null, Question::getQuestionTypeId, questionTypeId)
                // 科目隔离（V763）：快速开始/自定义训练按卷取题——数一/二/三/408 不互串
                .eq(schemeId != null, Question::getSchemeId, schemeId)
                .orderByAsc(Question::getId)
                .last("LIMIT " + Math.min(Math.max(limit, 1), 200));
        if (kpNodeId != null) {
            wrapper.apply("id IN (SELECT question_id FROM qb_question_kp WHERE kp_node_id = {0})", kpNodeId);
        }
        return questionMapper.selectList(wrapper).stream().map(Question::getId).toList();
    }

    @Override
    public List<Long> selectByFilter(com.yanxi.question.api.QuestionApi.PracticeFilter filter) {
        // 红线基底：REAL_EXAM + PUBLISHED + DISTINCT（同题多来源证据不重复，指令 §21）
        // LEFT JOIN 试卷（V763）：未挂卷但直挂 scheme 的题（自动采集）不再被 INNER JOIN 丢失；
        // 年份过滤依赖 paper（无挂卷题自然被年份条件排除——真题应挂卷，审核台补）。
        StringBuilder sql = new StringBuilder("SELECT DISTINCT q.id FROM qb_question q "
                + "LEFT JOIN qb_paper_question pq ON pq.question_id = q.id "
                + "LEFT JOIN qb_paper p ON p.id = pq.paper_id WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        sql.append("AND q.origin = 'REAL_EXAM' AND q.publish_status = 'PUBLISHED' ");
        if (filter.knowledgePointIds() != null && !filter.knowledgePointIds().isEmpty()) {
            // KP 集合内 OR（展开后的子树节点集合由调用方给出）
            sql.append("AND q.id IN (SELECT question_id FROM qb_question_kp WHERE kp_node_id IN (");
            appendPlaceholders(sql, params, filter.knowledgePointIds());
            sql.append(")) ");
        }
        if (filter.patternIds() != null && !filter.patternIds().isEmpty()) {
            sql.append("AND q.id IN (SELECT question_id FROM tax_question_pattern_link WHERE pattern_id IN (");
            appendPlaceholders(sql, params, filter.patternIds());
            sql.append(")) ");
        }
        if (filter.questionTypeIds() != null && !filter.questionTypeIds().isEmpty()) {
            sql.append("AND q.question_type_id IN (");
            appendPlaceholders(sql, params, filter.questionTypeIds());
            sql.append(") ");
        }
        if (filter.yearFrom() != null) {
            sql.append("AND p.year >= ? ");
            params.add(filter.yearFrom());
        }
        if (filter.yearTo() != null) {
            sql.append("AND p.year <= ? ");
            params.add(filter.yearTo());
        }
        if (filter.difficultyMin() != null) {
            sql.append("AND q.difficulty >= ? ");
            params.add(filter.difficultyMin());
        }
        if (filter.difficultyMax() != null) {
            sql.append("AND q.difficulty <= ? ");
            params.add(filter.difficultyMax());
        }
        if (filter.schemeId() != null) {
            // 双通道（V763）：题目直挂 scheme 优先，试卷推导兜底（历史数据回填前后均正确）
            sql.append("AND (q.scheme_id = ? OR p.scheme_id = ?) ");
            params.add(filter.schemeId());
            params.add(filter.schemeId());
        }
        sql.append("ORDER BY q.id ");
        sql.append("RANDOM".equals(filter.order()) ? "DESC " : "ASC ");
        sql.append("LIMIT ").append(Math.min(Math.max(filter.limit() == null ? 200 : filter.limit(), 1), 500));
        return jdbc.queryForList(sql.toString(), params.toArray()).stream()
                .map(row -> ((Number) row.get("id")).longValue())
                .toList();
    }

    private static void appendPlaceholders(StringBuilder sql, List<Object> params, List<Long> ids) {
        for (int i = 0; i < ids.size(); i++) {
            sql.append(i == 0 ? "?" : ",?");
            params.add(ids.get(i));
        }
    }

    @Override
    public List<Map<String, Object>> similarQuestions(Long questionId, int limit) {
        Question self = require(questionId);
        // v1 确定性规则（指令 §10）：同 Primary Pattern → 同 Primary KP，难度 ±1，年份不同优先
        List<Map<String, Object>> out = new ArrayList<>();
        List<Map<String, Object>> selfPatterns = patternsOfQuestion(questionId);
        Long primaryPattern =
                selfPatterns.isEmpty() ? null : (Long) selfPatterns.get(0).get("patternId");
        if (primaryPattern != null) {
            out.addAll(similarBy(
                    "SELECT DISTINCT q.id, p.year FROM qb_question q "
                            + "JOIN tax_question_pattern_link l ON l.question_id = q.id AND l.pattern_id = ? AND l.is_primary = 1 "
                            + "JOIN qb_paper_question pq ON pq.question_id = q.id JOIN qb_paper p ON p.id = pq.paper_id "
                            + "WHERE q.id != ? AND q.origin='REAL_EXAM' AND q.publish_status='PUBLISHED' "
                            + "AND q.difficulty BETWEEN ? AND ? ORDER BY p.year DESC, RAND() LIMIT ?",
                    primaryPattern,
                    questionId,
                    difficultyOr(self, -1),
                    difficultyOr(self, 1),
                    limit));
        }
        if (out.size() < limit && self.getKpPrimaryId() != null) {
            out.addAll(similarBy(
                    "SELECT DISTINCT q.id, p.year FROM qb_question q "
                            + "JOIN qb_question_kp k ON k.question_id = q.id AND k.kp_node_id = ? AND k.is_primary = 1 "
                            + "JOIN qb_paper_question pq ON pq.question_id = q.id JOIN qb_paper p ON p.id = pq.paper_id "
                            + "WHERE q.id != ? AND q.origin='REAL_EXAM' AND q.publish_status='PUBLISHED' "
                            + "AND q.difficulty BETWEEN ? AND ? ORDER BY p.year DESC, RAND() LIMIT ?",
                    self.getKpPrimaryId(),
                    questionId,
                    difficultyOr(self, -1),
                    difficultyOr(self, 1),
                    limit - out.size()));
        }
        // 去重（同题可能同时命中两路）
        java.util.LinkedHashMap<Long, Map<String, Object>> uniq = new java.util.LinkedHashMap<>();
        for (Map<String, Object> m : out) {
            uniq.putIfAbsent((Long) m.get("id"), m);
        }
        return uniq.values().stream().limit(limit).toList();
    }

    private List<Map<String, Object>> similarBy(String sql, Object... params) {
        return jdbc.queryForList(sql, params).stream()
                .map(row -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", ((Number) row.get("id")).longValue());
                    m.put("year", row.get("year") == null ? null : ((Number) row.get("year")).intValue());
                    return m;
                })
                .toList();
    }

    private static int difficultyOr(Question q, int delta) {
        return q.getDifficulty() == null ? Math.max(1, 3 + delta) : Math.min(5, Math.max(1, q.getDifficulty() + delta));
    }

    @Override
    public List<Map<String, Object>> patternsOfQuestion(Long questionId) {
        // 复合主键表（无 id 列）——JdbcTemplate 直查（参数绑定）
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT pattern_id, is_primary, confidence, verified FROM tax_question_pattern_link "
                        + "WHERE question_id = ? ORDER BY is_primary DESC",
                questionId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (var row : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("patternId", ((Number) row.get("pattern_id")).longValue());
            Object primary = row.get("is_primary");
            Object verified = row.get("verified");
            m.put("isPrimary", primary instanceof Boolean b ? b : ((Number) primary).intValue() == 1);
            m.put("confidence", row.get("confidence"));
            m.put("verified", verified instanceof Boolean b2 ? b2 : ((Number) verified).intValue() == 1);
            out.add(m);
        }
        return out;
    }

    private Question require(Long id) {
        Question q = questionMapper.selectById(id);
        if (q == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题目不存在：" + id);
        }
        return q;
    }

    @Override
    public Map<Long, Map<String, Long>> formulaFallbacks(List<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Map.of();
        }
        String in = String.join(",", java.util.Collections.nCopies(questionIds.size(), "?"));
        List<Object> params = new java.util.ArrayList<>(questionIds);
        params.add("SUSPECT");
        params.add("FAILED");
        Map<Long, Map<String, Long>> out = new java.util.HashMap<>();
        try {
            for (Map<String, Object> r : jdbc.queryForList(
                    "SELECT question_id, id, latex FROM qb_formula WHERE question_id IN (" + in + ") "
                            + "AND status IN (?, ?)",
                    params.toArray())) {
                Long qid = ((Number) r.get("question_id")).longValue();
                String latex = String.valueOf(r.get("latex"));
                if (latex != null && !latex.isBlank()) {
                    out.computeIfAbsent(qid, k -> new java.util.HashMap<>())
                            .putIfAbsent(latex, ((Number) r.get("id")).longValue());
                }
            }
        } catch (org.springframework.dao.DataAccessException e) {
            // 表未建（低配环境）不阻断题目输出——治理链部署后自然生效
            return Map.of();
        }
        return out;
    }

    /** 递归为 latex 块（含 options/groups 内嵌块）注入 fallbackFormulaId。 */
    @SuppressWarnings("unchecked")
    private Object withFormulaFallback(Object blocks, Map<String, Long> fb) {
        if (fb.isEmpty() || !(blocks instanceof List<?> list)) {
            return blocks;
        }
        for (Object o : list) {
            if (o instanceof Map<?, ?> m && "latex".equals(m.get("type"))) {
                Object latex = m.get("latex");
                Long fid = latex == null ? null : fb.get(String.valueOf(latex));
                if (fid != null) {
                    ((Map<String, Object>) m).put("fallbackFormulaId", fid);
                }
            } else if (o instanceof Map<?, ?> m && m.get("blocks") instanceof List<?> inner) {
                // group 块（blocks 子数组）与 options（key + blocks）两种容器
                withFormulaFallback(inner, fb);
            }
        }
        return blocks;
    }

    private Map<String, Object> coreMap(Question q) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", q.getId());
        m.put("uuid", q.getUuid());
        m.put("origin", q.getOrigin());
        m.put("questionTypeId", q.getQuestionTypeId());
        m.put("difficulty", q.getDifficulty());
        m.put("verificationStatus", q.getVerificationStatus());
        m.put("publishStatus", q.getPublishStatus());
        m.put("kpPrimaryId", q.getKpPrimaryId());
        m.put("sourceAssetId", q.getSourceAssetId());
        m.put("sourcePage", q.getSourcePage());
        m.put("sourceBbox", readJson(q.getSourceBbox()));
        m.put("stemText", q.getStemText());
        return m;
    }

    private void applyMainField(Question q, String field, Object value) {
        switch (field) {
            case "questionTypeId" -> q.setQuestionTypeId(value == null ? null : Long.valueOf(value.toString()));
            case "difficulty" -> q.setDifficulty(value == null ? null : Integer.valueOf(value.toString()));
            case "kpPrimaryId" -> q.setKpPrimaryId(value == null ? null : Long.valueOf(value.toString()));
            case "sourcePage" -> q.setSourcePage(value == null ? null : Integer.valueOf(value.toString()));
            case "sourceBbox" -> q.setSourceBbox(writeJson(value));
            case "stemText" -> q.setStemText(value == null ? null : value.toString());
            case "expectedSeconds" -> q.setExpectedSeconds(value == null ? null : Integer.valueOf(value.toString()));
            default -> throw new ApiException(ErrorCode.BAD_REQUEST, "未支持字段：" + field);
        }
    }

    private void updateContent(Long questionId, String column, Object value) {
        QuestionContent c = contentMapper.selectById(questionId);
        if (c == null) {
            c = new QuestionContent();
            c.setQuestionId(questionId);
            c.setContentBlocks("[]");
            c.setOptions("[]");
            c.setAnswer("null");
            c.setExplanationBlocks("[]");
            c.setOriginalOptions("[]");
            contentMapper.insert(c);
        }
        String json = writeJson(value);
        switch (column) {
            case "content_blocks" -> c.setContentBlocks(json);
            case "options" -> c.setOptions(json);
            case "answer" -> c.setAnswer(json);
            default -> throw new ApiException(ErrorCode.BAD_REQUEST, "未支持内容字段：" + column);
        }
        contentMapper.updateById(c);
    }

    private String writeJson(Object value) {
        try {
            if (value instanceof String s) {
                // 字符串形式必须是合法 JSON
                objectMapper.readTree(s);
                return s;
            }
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "JSON 序列化失败：" + e.getMessage());
        }
    }

    private JsonNode readJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }
}
