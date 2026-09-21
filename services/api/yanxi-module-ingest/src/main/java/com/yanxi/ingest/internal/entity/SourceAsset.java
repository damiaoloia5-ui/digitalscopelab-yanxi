package com.yanxi.ingest.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 物理文件（qb_source_asset）：sha256 唯一 = 去重锚点，重复上传复用不复制。 */
@Getter
@Setter
@TableName("qb_source_asset")
public class SourceAsset {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long sourceId;

    private String fileType;

    private String storageKey;

    private String sha256;

    private String mime;

    private Long sizeBytes;

    private Integer pageCount;

    private Long uploadedBy;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
