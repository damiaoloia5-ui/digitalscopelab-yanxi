package com.yanxi.question.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 题目-考法关联（tax_question_pattern_link；P1 建表 / P4 治理）。 */
@Getter
@Setter
@TableName("tax_question_pattern_link")
public class QuestionPatternLink {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long questionId;

    private Long patternId;

    private Boolean isPrimary;

    private Double confidence;

    private String source;

    private Boolean verified;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
