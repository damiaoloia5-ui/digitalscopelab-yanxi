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
}
