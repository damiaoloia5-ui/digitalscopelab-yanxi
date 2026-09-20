package com.yanxi.taxonomy.internal.entity;

import java.time.LocalDateTime;
import java.util.Map;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;

import lombok.Getter;
import lombok.Setter;

/** 题型字典（tax_question_type，计划书 13.1）。 */
@Getter
@Setter
@TableName(value = "tax_question_type", autoResultMap = true)
public class QuestionType {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String code;

    private String name;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> answerSchema;

    private String gradingRoute;

    private Integer sortOrder;

    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
