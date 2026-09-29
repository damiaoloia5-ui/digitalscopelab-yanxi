package com.yanxi.question.internal.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.question.internal.dto.QuestionDtos.PageResponse;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionSummary;
import com.yanxi.question.internal.entity.Question;
import com.yanxi.question.internal.entity.QuestionContent;
import com.yanxi.question.internal.entity.SubQuestion;
import com.yanxi.question.internal.mapper.QuestionContentMapper;
import com.yanxi.question.internal.mapper.QuestionKpMapper;
import com.yanxi.question.internal.mapper.QuestionMapper;
import com.yanxi.question.internal.mapper.SubQuestionMapper;
import com.yanxi.question.internal.model.ContentBlock;
import com.yanxi.question.internal.model.OptionBlock;

/**
 * 题目人工录入/查询服务（Phase 1；Pipeline 录入 Phase 2 接入同一存储）。
 * 红线（计划书 3.1/11.4）：
 * - origin 强制存在，AI_VARIANT 必须挂母题；
 * - 用户侧可见查询（visiblePage）无条件强制 origin=REAL_EXAM + publish_status=PUBLISHED；
 * - original_content 只读：仅创建时写入，更新忽略。
 */
@Service
@Validated
public class QuestionAdminService {

    private final QuestionMapper questionMapper;

    private final QuestionContentMapper contentMapper;

    private final SubQuestionMapper subQuestionMapper;

    private final QuestionKpMapper questionKpMapper;

    private final ObjectMapper objectMapper;

    private final com.yanxi.taxonomy.api.TaxonomyQueryApi taxonomyQueryApi;

    private final com.yanxi.question.internal.service.ChoiceRuleRegistry choiceRuleRegistry;

    public QuestionAdminService(
            QuestionMapper questionMapper,
            QuestionContentMapper contentMapper,
            SubQuestionMapper subQuestionMapper,
            QuestionKpMapper questionKpMapper,
            ObjectMapper objectMapper,
            com.yanxi.taxonomy.api.TaxonomyQueryApi taxonomyQueryApi,
            ChoiceRuleRegistry choiceRuleRegistry) {
        this.questionMapper = questionMapper;
        this.contentMapper = contentMapper;
        this.subQuestionMapper = subQuestionMapper;
        this.questionKpMapper = questionKpMapper;
        this.objectMapper = objectMapper;
        this.taxonomyQueryApi = taxonomyQueryApi;
        this.choiceRuleRegistry = choiceRuleRegistry;
    }

    @Transactional
    public Question create(com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest request) {
        validateBusinessRules(request, null);
        Question question = new Question();
        question.setUuid(UUID.randomUUID().toString());
        question.setOrigin(request.origin());
        question.setVariantOfQuestionId(request.variantOfQuestionId());
        question.setQuestionTypeId(request.questionTypeId());
        question.setSchemeId(request.schemeId());
        question.setDifficulty(request.difficulty());
        question.setDifficultySource(request.difficulty() == null ? null : "ESTIMATED");
        question.setExpectedSeconds(request.expectedSeconds());
        question.setSourceAssetId(request.sourceAssetId());
        question.setVerificationStatus("RAW");
        question.setPublishStatus("DRAFT");
        question.setOptionShuffleAllowed(Boolean.TRUE.equals(request.optionShuffleAllowed()));
        question.setShuffleRule(toJson(request.shuffleRule()));
        question.setKpPrimaryId(request.kpPrimaryNodeId());
        question.setOriginalContent(request.originalContent());
        question.setStemText(request.stemText());
        questionMapper.insert(question);
        insertContentAndRelations(question.getId(), request);
        return question;
    }

    @Transactional
    public Question update(Long id, com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest request) {
        Question question = require(id);
        validateBusinessRules(request, id);
        question.setOrigin(request.origin());
        question.setVariantOfQuestionId(request.variantOfQuestionId());
        question.setQuestionTypeId(request.questionTypeId());
        question.setSchemeId(request.schemeId());
        question.setSourceAssetId(request.sourceAssetId());
        question.setDifficulty(request.difficulty());
        question.setExpectedSeconds(request.expectedSeconds());
        question.setOptionShuffleAllowed(Boolean.TRUE.equals(request.optionShuffleAllowed()));
        question.setShuffleRule(toJson(request.shuffleRule()));
        question.setKpPrimaryId(request.kpPrimaryNodeId());
        question.setStemText(request.stemText());
        // originalContent 为只读证据字段：更新一律忽略（计划书 10.1）
        questionMapper.updateById(question);
        contentMapper.deleteById(question.getId());
        questionKpMapper.delete(new LambdaQueryWrapper<com.yanxi.question.internal.entity.QuestionKp>()
                .eq(com.yanxi.question.internal.entity.QuestionKp::getQuestionId, question.getId()));
        subQuestionMapper.delete(
                new LambdaQueryWrapper<SubQuestion>().eq(SubQuestion::getQuestionId, question.getId()));
        insertContentAndRelations(question.getId(), request);
        return question;
    }

    public Question require(Long id) {
        Question question = questionMapper.selectById(id);
        if (question == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题目不存在：" + id);
        }
        return question;
    }

    public com.yanxi.question.internal.dto.QuestionDtos.QuestionDetail detail(Long id) {
        Question question = require(id);
        QuestionContent content = contentMapper.selectById(id);
        List<SubQuestion> subs = subQuestionMapper.selectList(new LambdaQueryWrapper<SubQuestion>()
                .eq(SubQuestion::getQuestionId, id)
                .orderByAsc(SubQuestion::getSortOrder));
        List<Long> kpIds = questionKpMapper
                .selectList(new LambdaQueryWrapper<com.yanxi.question.internal.entity.QuestionKp>()
                        .eq(com.yanxi.question.internal.entity.QuestionKp::getQuestionId, id))
                .stream()
                .map(com.yanxi.question.internal.entity.QuestionKp::getKpNodeId)
                .toList();
        List<ContentBlock> stem = fromJson(
                content == null ? null : content.getContentBlocks(), new TypeReference<List<ContentBlock>>() {});
        List<OptionBlock> options =
                fromJson(content == null ? null : content.getOptions(), new TypeReference<List<OptionBlock>>() {});
        List<ContentBlock> explanation = fromJson(
                content == null ? null : content.getExplanationBlocks(), new TypeReference<List<ContentBlock>>() {});
        Map<String, Object> answer =
                fromJson(content == null ? null : content.getAnswer(), new TypeReference<Map<String, Object>>() {});
        Map<String, Object> shuffleRule =
                fromJson(question.getShuffleRule(), new TypeReference<Map<String, Object>>() {});
        return new com.yanxi.question.internal.dto.QuestionDtos.QuestionDetail(
                question.getId(),
                question.getUuid(),
                question.getOrigin(),
                question.getVariantOfQuestionId(),
                question.getQuestionTypeId(),
                question.getDifficulty(),
                question.getDifficultySource(),
                question.getExpectedSeconds(),
                question.getVerificationStatus(),
                question.getPublishStatus(),
                question.getOptionShuffleAllowed(),
                shuffleRule,
                question.getKpPrimaryId(),
                kpIds,
                question.getOriginalContent(),
                question.getStemText(),
                stem,
                options,
                answer,
                explanation,
                subs.stream()
                        .map(s -> new com.yanxi.question.internal.dto.QuestionDtos.SubQuestionResponse(
                                s.getId(),
                                s.getSortOrder(),
                                s.getQuestionNoText(),
                                fromJson(s.getContentBlocks(), new TypeReference<List<ContentBlock>>() {}),
                                fromJson(s.getAnswer(), new TypeReference<Map<String, Object>>() {}),
                                s.getScore()))
                        .toList());
    }

    /** 后台分页列表（可含未发布与非真题来源——仅限管理面）。 */
    public PageResponse<QuestionSummary> adminPage(
            Long paperId,
            Long questionTypeId,
            String origin,
            String publishStatus,
            Long kpNodeId,
            long page,
            long size) {
        LambdaQueryWrapper<Question> wrapper = new LambdaQueryWrapper<Question>()
                .eq(questionTypeId != null, Question::getQuestionTypeId, questionTypeId)
                .eq(origin != null && !origin.isBlank(), Question::getOrigin, origin)
                .eq(publishStatus != null && !publishStatus.isBlank(), Question::getPublishStatus, publishStatus)
                .orderByDesc(Question::getId);
        if (kpNodeId != null) {
            // 参数化子查询（MP apply 占位符 = 预编译参数绑定，非拼接）
            wrapper.apply("id IN (SELECT question_id FROM qb_question_kp WHERE kp_node_id = {0})", kpNodeId);
        }
        if (paperId != null) {
            wrapper.apply("id IN (SELECT question_id FROM qb_paper_question WHERE paper_id = {0})", paperId);
        }
        Page<Question> result = questionMapper.selectPage(Page.of(page, size), wrapper);
        return new PageResponse<>(
                result.getRecords().stream().map(this::toSummary).toList(),
                result.getTotal(),
                result.getCurrent(),
                result.getSize());
    }

    /** 发布/下架（P3：训练域联调；正式发布应走 ingest 审核门禁——此处仅供已 HUMAN_VERIFIED 题提权）。 */
    @Transactional
    public void setPublish(Long id, boolean published) {
        Question q = require(id);
        q.setPublishStatus(published ? "PUBLISHED" : "DRAFT");
        questionMapper.updateById(q);
    }

    /**
     * 用户侧可见查询（红线，计划书 3.1/16.5）：
     * 无条件强制 origin=REAL_EXAM 且 publish_status=PUBLISHED，其余过滤叠加其上。
     */
    public PageResponse<QuestionSummary> visiblePage(Long questionTypeId, Long kpNodeId, long page, long size) {
        LambdaQueryWrapper<Question> wrapper = new LambdaQueryWrapper<Question>()
                .eq(Question::getOrigin, Question.ORIGIN_REAL_EXAM)
                .eq(Question::getPublishStatus, "PUBLISHED")
                .eq(questionTypeId != null, Question::getQuestionTypeId, questionTypeId)
                .orderByDesc(Question::getId);
        if (kpNodeId != null) {
            wrapper.apply("id IN (SELECT question_id FROM qb_question_kp WHERE kp_node_id = {0})", kpNodeId);
        }
        Page<Question> result = questionMapper.selectPage(Page.of(page, size), wrapper);
        return new PageResponse<>(
                result.getRecords().stream().map(this::toSummary).toList(),
                result.getTotal(),
                result.getCurrent(),
                result.getSize());
    }

    // ---------- 校验 ----------

    private void validateBusinessRules(
            com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest request, Long selfId) {
        if (Question.ORIGIN_AI_VARIANT.equals(request.origin()) && request.variantOfQuestionId() == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "AI_VARIANT 题必须指定母题 variantOfQuestionId");
        }
        if (request.variantOfQuestionId() != null) {
            Question parent = questionMapper.selectById(request.variantOfQuestionId());
            if (parent == null || parent.getId().equals(selfId)) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "母题不存在或指向自身");
            }
        }
        if (request.kpPrimaryNodeId() == null
                && request.kpNodeIds() != null
                && !request.kpNodeIds().isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "挂载知识点时必须指定主知识点 kpPrimaryNodeId");
        }
        Set<Long> kpIds = new LinkedHashSet<>();
        if (request.kpNodeIds() != null) {
            kpIds.addAll(request.kpNodeIds());
        }
        if (request.kpPrimaryNodeId() != null) {
            kpIds.add(request.kpPrimaryNodeId());
        }
        if (!kpIds.isEmpty() && !taxonomyQueryApi.allNodesExist(kpIds)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "存在无效的知识点节点 id");
        }
        validateChoiceAnswerIfApplicable(request);
    }

    /** 选择类题型：answer.correctKeys 非空且 ⊆ 选项 keys（确定性批改前提，计划书 22 章）。 */
    private void validateChoiceAnswerIfApplicable(
            com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest request) {
        if (!choiceRuleRegistry.isChoiceType(request.questionTypeId())) {
            return;
        }
        if (request.options() == null || request.options().isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "选择题必须提供选项");
        }
        Set<String> optionKeys = new LinkedHashSet<>();
        request.options().forEach(option -> optionKeys.add(option.key()));
        if (optionKeys.size() != request.options().size()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "选项 key 重复");
        }
        JsonNode correctKeys = objectMapper.valueToTree(request.answer()).path("correctKeys");
        if (!correctKeys.isArray() || correctKeys.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "选择题 answer.correctKeys 不能为空");
        }
        for (JsonNode key : correctKeys) {
            if (!optionKeys.contains(key.asText())) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "answer.correctKeys 含不存在的选项 key：" + key.asText());
            }
        }
    }

    private void insertContentAndRelations(
            Long questionId, com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest request) {
        QuestionContent content = new QuestionContent();
        content.setQuestionId(questionId);
        content.setContentBlocks(toJsonBlocks(request.stemBlocks()));
        content.setOptions(toJsonOptions(request.options()));
        content.setAnswer(toJson(request.answer()));
        content.setExplanationBlocks(toJsonBlocks(request.explanationBlocks()));
        // originalOptions 首次创建时与 options 一致（原始顺序快照，只读）
        content.setOriginalOptions(request.options() == null ? null : toJsonOptions(request.options()));
        contentMapper.insert(content);

        if (request.kpPrimaryNodeId() != null) {
            Set<Long> kpIds = new LinkedHashSet<>();
            if (request.kpNodeIds() != null) {
                kpIds.addAll(request.kpNodeIds());
            }
            kpIds.add(request.kpPrimaryNodeId());
            for (Long kpId : kpIds) {
                com.yanxi.question.internal.entity.QuestionKp link =
                        new com.yanxi.question.internal.entity.QuestionKp();
                link.setQuestionId(questionId);
                link.setKpNodeId(kpId);
                link.setIsPrimary(kpId.equals(request.kpPrimaryNodeId()));
                link.setSource("HUMAN");
                link.setVerified(true);
                questionKpMapper.insert(link);
            }
        }
        if (request.subQuestions() != null) {
            List<SubQuestion> subs = new ArrayList<>();
            for (int i = 0; i < request.subQuestions().size(); i++) {
                var dto = request.subQuestions().get(i);
                SubQuestion sub = new SubQuestion();
                sub.setQuestionId(questionId);
                sub.setSortOrder(dto.sortOrder() == null ? i + 1 : dto.sortOrder());
                sub.setQuestionNoText(dto.questionNoText());
                sub.setContentBlocks(toJsonBlocks(dto.stemBlocks()));
                sub.setAnswer(toJson(dto.answer()));
                sub.setScore(dto.score());
                subs.add(sub);
            }
            subs.forEach(subQuestionMapper::insert);
        }
    }

    // ---------- 序列化 ----------

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "内容块序列化失败：" + e.getMessage());
        }
    }

    private static final TypeReference<List<ContentBlock>> BLOCK_LIST_TYPE = new TypeReference<>() {};

    private static final TypeReference<List<OptionBlock>> OPTION_LIST_TYPE = new TypeReference<>() {};

    /** 多态内容块必须按声明类型序列化，否则丢失 type 判别字段（反序列化侧强依赖它）。 */
    private String toJsonBlocks(List<ContentBlock> blocks) {
        if (blocks == null) {
            return null;
        }
        try {
            return objectMapper.writerFor(BLOCK_LIST_TYPE).writeValueAsString(blocks);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "内容块序列化失败：" + e.getMessage());
        }
    }

    private String toJsonOptions(List<OptionBlock> options) {
        if (options == null) {
            return null;
        }
        try {
            return objectMapper.writerFor(OPTION_LIST_TYPE).writeValueAsString(options);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "选项序列化失败：" + e.getMessage());
        }
    }

    private <T> T fromJson(String json, TypeReference<T> type) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "题目内容反序列化失败：" + e.getMessage());
        }
    }

    private QuestionSummary toSummary(Question question) {
        String preview = question.getStemText();
        if (preview != null && preview.length() > 60) {
            preview = preview.substring(0, 60);
        }
        return new QuestionSummary(
                question.getId(),
                question.getUuid(),
                question.getOrigin(),
                question.getQuestionTypeId(),
                question.getDifficulty(),
                question.getVerificationStatus(),
                question.getPublishStatus(),
                preview,
                question.getKpPrimaryId());
    }
}
