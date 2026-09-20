package com.yanxi.question.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 子题（qb_sub_question，计划书 11.3）。 */
@Getter
@Setter
@TableName("qb_sub_question")
public class SubQuestion {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long questionId;

    private Integer sortOrder;

    private String questionNoText;

    private String contentBlocks;

    private String answer;

    private Double score;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
