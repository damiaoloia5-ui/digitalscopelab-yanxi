package com.yanxi.practice.internal.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 题目实例（pr_question_instance）：训练中的题目——快照 + 洗牌映射 + 得分权重。
 * 历史训练永远看到作答时的题目版本（快照不可变）。
 */
@Getter
@Setter
@TableName("pr_question_instance")
public class QuestionInstance {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long sessionId;

    private Long questionId;

    private Integer displayOrder;

    private String snapshot;

    private Integer snapshotVersion;

    private String optionPermutation;

    private BigDecimal scoreWeight;

    private String status;

    private LocalDateTime answeredAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    public static final String STATUS_NOT_VISITED = "NOT_VISITED";
    public static final String STATUS_ANSWERED = "ANSWERED";
    public static final String STATUS_FLAGGED = "FLAGGED";
    public static final String STATUS_UNANSWERED = "UNANSWERED";
}
