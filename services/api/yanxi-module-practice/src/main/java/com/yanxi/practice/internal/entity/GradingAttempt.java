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
 * 判分结果（gr_attempt）：规则评分主记录；manual_score/ai_confidence/detail 为 P9 AI/人工批改预留。
 */
@Getter
@Setter
@TableName("gr_attempt")
public class GradingAttempt {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String uuid;

    private Long userId;

    private Long questionId;

    private Long sessionId;

    private Long instanceId;

    private String answer;

    private String result;

    private BigDecimal scoreAwarded;

    private BigDecimal maxScore;

    private Integer timeSpentMs;

    private Integer hintUsedCount;

    private String gradedBy;

    private BigDecimal aiConfidence;

    private String detail;

    private BigDecimal manualScore;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    public static final String RESULT_CORRECT = "CORRECT";
    public static final String RESULT_WRONG = "WRONG";
    public static final String RESULT_PARTIAL = "PARTIAL";
    public static final String RESULT_UNGRADED = "UNGRADED";
}
