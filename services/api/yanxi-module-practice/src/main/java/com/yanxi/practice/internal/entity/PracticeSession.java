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

/** 训练会话（pr_session）：一次训练过程，题目静态资产与用户行为分离的核心。 */
@Getter
@Setter
@TableName("pr_session")
public class PracticeSession {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String uuid;

    private Long userId;

    private String mode;

    private Long paperId;

    private String configSnapshot;

    private String questionIds;

    private String status;

    private BigDecimal totalScore;

    private Integer durationSeconds;

    private LocalDateTime deadlineAt;

    private LocalDateTime pausedAt;

    private Integer remainingSeconds;

    @TableField("client_session_key")
    private String clientSessionKey;

    private LocalDateTime startedAt;

    private LocalDateTime submittedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    public static final String MODE_PAPER = "PAPER";
    public static final String MODE_SPECIAL = "SPECIAL";
    public static final String MODE_CUSTOM = "CUSTOM";

    public static final String STATUS_CREATED = "CREATED";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_PAUSED = "PAUSED";
    public static final String STATUS_SUBMITTED = "SUBMITTED";
    public static final String STATUS_FINISHED = "FINISHED";
    public static final String STATUS_ABANDONED = "ABANDONED";
}
