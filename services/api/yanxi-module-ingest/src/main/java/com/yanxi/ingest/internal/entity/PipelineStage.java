package com.yanxi.ingest.internal.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 管线阶段（ai_pipeline_stage）：每次执行一行（run+stage+attempt 唯一）。
 * 保留引擎版本/参数/产物键/错误/耗时 —— 审核与复现依据（计划书 14.2）。
 */
@Getter
@Setter
@TableName("ai_pipeline_stage")
public class PipelineStage {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long runId;

    private String stageCode;

    private Integer attempt;

    private String status;

    private String engine;

    private String engineVersion;

    private String params;

    private String artifactKeys;

    private String error;

    private BigDecimal seconds;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    public static final String[] STAGE_CODES = {
        "INGEST",
        "PREPROCESS",
        "LAYOUT",
        "OCR",
        "FORMULA",
        "STRUCTURE",
        "QUESTION_SPLIT",
        "ANSWER_EXTRACT",
        "ANSWER_MATCH",
        "ANNOTATION",
        "QUALITY_CHECK",
        "REVIEW_PREP"
    };
}
