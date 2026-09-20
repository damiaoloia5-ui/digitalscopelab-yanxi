package com.yanxi.question.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 题目附件（qb_attachment；P1 用于登记原始截图元数据，文件本体走对象存储）。 */
@Getter
@Setter
@TableName("qb_attachment")
public class Attachment {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long questionId;

    private String kind;

    private String storageKey;

    private Integer width;

    private Integer height;

    private String bbox;

    private Integer sourcePage;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
