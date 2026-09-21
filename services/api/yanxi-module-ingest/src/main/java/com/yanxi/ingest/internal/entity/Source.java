package com.yanxi.ingest.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 来源登记（qb_source，计划书 10.2）：任何进入库的文件必须有 source 记录。 */
@Getter
@Setter
@TableName("qb_source")
public class Source {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;

    private String url;

    private String type;

    private String credibility;

    private String licenseStatus;

    private String authorizationNote;

    private Boolean publishable;

    private String note;

    private Long createdBy;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
