package com.yanxi.ingest.internal.entity;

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
 * 公式候选（ai_formula_candidate，计划书 15.1 四件套）：
 * LaTeX（主）+ 原始截图（crop_key）+ OCR 原文 + KaTeX 校验状态。
 * KaTeX 通过只代表语法合法，不代表公式正确 —— CONFIRMED 必须来自人工。
 */
@Getter
@Setter
@TableName("ai_formula_candidate")
public class FormulaCandidate {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long runId;

    private Integer page;

    private String bbox;

    private String cropKey;

    private String latexRaw;

    private String latexNormalized;

    private Boolean katexOk;

    private String katexError;

    private BigDecimal confidence;

    private String status;

    private Long questionId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
