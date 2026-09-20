package com.yanxi.question.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 卷内题目编排（qb_paper_question；UQ(paper_id, sort_order) 保护卷面顺序）。 */
@Getter
@Setter
@TableName("qb_paper_question")
public class PaperQuestion {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long paperId;

    private Long sectionId;

    private Long questionId;

    private Integer sortOrder;

    private Double score;

    private Double subScoreSum;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
