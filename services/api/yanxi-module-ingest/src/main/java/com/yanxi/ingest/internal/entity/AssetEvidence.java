package com.yanxi.ingest.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 同一物理文件的多来源证据（qb_source_asset_evidence）。 */
@Getter
@Setter
@TableName("qb_source_asset_evidence")
public class AssetEvidence {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long assetId;

    private Long sourceId;

    private String note;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
