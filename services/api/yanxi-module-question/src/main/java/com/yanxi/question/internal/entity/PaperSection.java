package com.yanxi.question.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 试卷 section（qb_paper_section）。 */
@Getter
@Setter
@TableName("qb_paper_section")
public class PaperSection {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long paperId;

    private Integer sortOrder;

    private String title;

    private Long questionTypeId;

    private String note;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
