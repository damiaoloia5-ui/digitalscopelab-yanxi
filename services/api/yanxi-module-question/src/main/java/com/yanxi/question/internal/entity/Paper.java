package com.yanxi.question.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 试卷（qb_paper）。 */
@Getter
@Setter
@TableName("qb_paper")
public class Paper {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String uuid;

    private Long examId;

    private Long schemeId;

    private Long schemeVersionId;

    private Integer year;

    private String name;

    private Long sourceAssetId;

    private Integer pageFrom;

    private Integer pageTo;

    private Boolean structureConfirmed;

    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
