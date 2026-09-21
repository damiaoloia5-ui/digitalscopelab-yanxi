package com.yanxi.ingest.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 任务投递账本（ai_task）：API → Redis Stream → worker；幂等与重试依据。 */
@Getter
@Setter
@TableName("ai_task")
public class AiTask {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String taskType;

    private String payload;

    private String status;

    private Long runId;

    private Long stageId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
