package com.yanxi.taxonomy.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 方案版本（tax_exam_scheme_version）：大纲年度化，范围差异纯配置（计划书 7/9 章）。 */
@Getter
@Setter
@TableName("tax_exam_scheme_version")
public class SchemeVersion {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long schemeId;

    private String name;

    private Integer yearFrom;

    private Integer yearTo;

    private String note;

    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
