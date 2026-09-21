package com.yanxi.ingest.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 人工审核任务（ai_review_task）：人机协同的默认路径载体（计划书 16.3）。
 * 答案冲突 priority=1（14.4：冲突未决不允许发布）。
 */
@Getter
@Setter
@TableName("ai_review_task")
public class ReviewTask {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long runId;

    private Long questionId;

    private String type;

    private Integer priority;

    private String status;

    private Long assignedTo;

    private String payload;

    private String resolution;

    private Integer reviewSeconds;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    private LocalDateTime resolvedAt;

    private Long resolvedBy;
}
