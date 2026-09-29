package com.yanxi.question.api;

import java.util.List;
import java.util.Map;

/**
 * Question 模块对外 API：题库与试卷的读写、审核、发布查询能力。
 * Phase 1–2 起按计划书 10–16 章实现；调用方：ingest（审核流）。
 */
public interface QuestionApi {

    /** 审核视图：题目主字段 + 内容 JSON（content_blocks/options/answer）。 */
    Map<String, Object> getForReview(Long questionId);

    /**
     * 审核编辑（人工修正）：仅允许白名单字段；original_content 永不改写。
     * 返回更新后的主字段快照（供修订记录）。
     */
    Map<String, Object> applyReviewEdit(Long questionId, Map<String, Object> edits);

    /** 质量链状态流转（RAW/PARSED/AI_CHECKED/HUMAN_VERIFIED）。 */
    void setVerificationStatus(Long questionId, String status);

    /** 发布状态流转（发布门禁由调用方 ingest 先行评估）。 */
    void setPublishStatus(Long questionId, String status);

    /** 主字段读取（门禁评估输入）。 */
    Map<String, Object> getCore(Long questionId);

    /** 按资产列出关联题目（审核台队列）。 */
    List<Map<String, Object>> listByAsset(Long sourceAssetId);

    /**
     * 训练侧读取（P3）：给定 ID 集合返回 PUBLISHED+REAL_EXAM 题目的完整训练数据
     * （blocks/options/answer/题型/洗牌配置/分值）。红线：非发布题自动排除。
     */
    List<Map<String, Object>> getPracticeData(List<Long> questionIds);

    /** 试卷结构（P3 原卷模式）：section 划分 + 题目顺序与分值。不存在返回 null。 */
    Map<String, Object> getPaperStructure(Long paperId);

    /** 用户侧可见题目 ID 候选（红线过滤 REAL_EXAM+PUBLISHED；训练抽题入口；schemeId=科目隔离 V763）。 */
    List<Long> visiblePracticeIds(Long questionTypeId, Long kpNodeId, Long schemeId, int limit);

    /**
     * P4 统一筛选（PracticeFilter 语义：各维度 AND；ids 集合内 OR）。
     * 红线：仅 REAL_EXAM+PUBLISHED；SELECT DISTINCT（同题多来源证据不重复）。
     */
    List<Long> selectByFilter(PracticeFilter filter);

    /** P7（15.4）：SUSPECT/FAILED 公式降级键 questionId → (latex → formulaId)。 */
    java.util.Map<Long, java.util.Map<String, Long>> formulaFallbacks(java.util.List<Long> questionIds);

    /** P4 统一筛选模型（指令 §12：字段 AND 语义，未来模式只换参数不换 SQL）。 */
    record PracticeFilter(
            Long schemeId,
            List<Long> knowledgePointIds,
            List<Long> patternIds,
            List<Long> questionTypeIds,
            Integer yearFrom,
            Integer yearTo,
            Integer difficultyMin,
            Integer difficultyMax,
            Integer limit,
            String order) {}

    /** P4 相似真题 v1：同 Primary Pattern 优先 → 同 Primary KP 降级（无 Embedding）。 */
    List<Map<String, Object>> similarQuestions(Long questionId, int limit);

    /** 题目挂载的考法（primary 先出）。 */
    List<Map<String, Object>> patternsOfQuestion(Long questionId);
}
