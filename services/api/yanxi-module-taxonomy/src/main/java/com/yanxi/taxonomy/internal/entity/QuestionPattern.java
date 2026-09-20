package com.yanxi.taxonomy.internal.entity;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;

import lombok.Getter;
import lombok.Setter;

/** 考法模型（tax_question_pattern，计划书 13.2；P1 建表+最小 CRUD / P4 治理）。 */
@Getter
@Setter
@TableName(value = "tax_question_pattern", autoResultMap = true)
public class QuestionPattern {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long disciplineNodeId;

    private String slug;

    private String name;

    private String description;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> solutionModel;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> commonTraps;

    private String typicalDifficulty;

    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
