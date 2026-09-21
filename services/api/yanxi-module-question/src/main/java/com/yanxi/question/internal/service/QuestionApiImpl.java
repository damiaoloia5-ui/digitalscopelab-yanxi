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

    public QuestionApiImpl(
            QuestionMapper questionMapper, QuestionContentMapper contentMapper, ObjectMapper objectMapper) {
        this.questionMapper = questionMapper;
        this.contentMapper = contentMapper;
        this.objectMapper = objectMapper;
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
