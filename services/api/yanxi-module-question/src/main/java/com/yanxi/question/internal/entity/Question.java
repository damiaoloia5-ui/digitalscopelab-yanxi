package com.yanxi.question.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 题目主表（qb_question，窄表；宽内容见 QuestionContent）。
 * 红线：origin 非空，真题链路强制 REAL_EXAM；用户侧可见查询强制 origin+publish 过滤（19/16 章）。
 */
@Getter
@Setter
@TableName("qb_question")
public class Question {

    public static final String ORIGIN_REAL_EXAM = "REAL_EXAM";

    public static final String ORIGIN_DERIVED = "DERIVED";

    public static final String ORIGIN_AI_VARIANT = "AI_VARIANT";

    public static final String ORIGIN_AI_GENERATED = "AI_GENERATED";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String uuid;

    /** REAL_EXAM/DERIVED/AI_VARIANT/AI_GENERATED（数据库 NOT NULL 强约束）。 */
    private String origin;

    private Long variantOfQuestionId;

    private Long questionTypeId;

    /** 科目方案归属（数一/数二/数三/408；V763）。 */
    private Long schemeId;

    private Integer difficulty;

    private String difficultySource;

    private Integer expectedSeconds;

    private String verificationStatus;

    private String publishStatus;

    private Double confidence;

    private Boolean optionShuffleAllowed;

    private String shuffleRule;

    private Long kpPrimaryId;

    private Long sourceAssetId;

    private Integer sourcePage;

    private String sourceBbox;

    /** 只读原始文本（录入/解析时的对照证据，更新不允许覆盖）。 */
    private String originalContent;

    private String stemText;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
