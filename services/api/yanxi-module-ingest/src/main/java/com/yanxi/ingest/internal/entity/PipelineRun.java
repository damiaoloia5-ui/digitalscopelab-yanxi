package com.yanxi.ingest.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 管线运行（ai_pipeline_run）：一份 source_asset 一次运行；阶段化状态机载体。 */
@Getter
@Setter
@TableName("ai_pipeline_run")
public class PipelineRun {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String uuid;

    private Long assetId;

    private Long paperId;

    private String status;

    private String currentStage;

    private String engineVersions;

    private String params;

    private String error;

    private Long createdBy;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
