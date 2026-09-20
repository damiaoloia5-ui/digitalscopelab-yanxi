package com.yanxi.taxonomy.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 考试方案（tax_exam_scheme，数一/数二/408-STD…）。 */
@Getter
@Setter
@TableName("tax_exam_scheme")
public class ExamScheme {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long examId;

    private String code;

    private String name;

    private String description;

    private Long currentVersionId;

    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
