package com.yanxi.ingest.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 题目修订（qb_question_revision，计划书 10.3）：不改写历史，Before/After/原因/操作者。 */
@Getter
@Setter
@TableName("qb_question_revision")
public class QuestionRevision {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long questionId;

    private String snapshot;

    @TableField("before_snapshot")
    private String before;

    private String reason;

    private Long operatorId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
