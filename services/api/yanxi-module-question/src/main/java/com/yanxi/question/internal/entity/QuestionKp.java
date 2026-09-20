package com.yanxi.question.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 题目-知识点关联（qb_question_kp，一主多辅；计划书 12.2）。 */
@Getter
@Setter
@TableName("qb_question_kp")
public class QuestionKp {

    @TableId(type = IdType.ASSIGN_ID)
    private Long questionId;

    private Long kpNodeId;

    private Boolean isPrimary;

    private Double confidence;

    private String source;

    private Boolean verified;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
