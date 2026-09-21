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

    public QuestionApiImpl(
            QuestionMapper questionMapper,
            QuestionContentMapper contentMapper,
            ObjectMapper objectMapper,
            com.yanxi.question.internal.service.PaperAdminService paperAdminService) {
        this.questionMapper = questionMapper;
        this.contentMapper = contentMapper;
        this.objectMapper = objectMapper;
        this.paperAdminService = paperAdminService;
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
        for (Question q : questions) {
            QuestionContent c = contentMapper.selectById(q.getId());
            Map<String, Object> m = coreMap(q);
            m.put("contentBlocks", plain(readJson(c == null ? null : c.getContentBlocks())));
            m.put("options", plain(readJson(c == null ? null : c.getOptions())));
            m.put("answer", plain(readJson(c == null ? null : c.getAnswer())));
            m.put("optionShuffleAllowed", q.getOptionShuffleAllowed());
            m.put("shuffleRule", plain(readJson(q.getShuffleRule())));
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
    public List<Long> visiblePracticeIds(Long questionTypeId, Long kpNodeId, int limit) {
        var wrapper = Wrappers.<Question>lambdaQuery()
                .select(Question::getId)
                .eq(Question::getOrigin, "REAL_EXAM")
                .eq(Question::getPublishStatus, "PUBLISHED")
                .eq(questionTypeId != null, Question::getQuestionTypeId, questionTypeId)
                .orderByAsc(Question::getId)
                .last("LIMIT " + Math.min(Math.max(limit, 1), 200));
        if (kpNodeId != null) {
            wrapper.apply("id IN (SELECT question_id FROM qb_question_kp WHERE kp_node_id = {0})", kpNodeId);
        }
        return questionMapper.selectList(wrapper).stream().map(Question::getId).toList();
    }

    private Question require(Long id) {
        Question q = questionMapper.selectById(id);
        if (q == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题目不存在：" + id);
        }
        return q;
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
