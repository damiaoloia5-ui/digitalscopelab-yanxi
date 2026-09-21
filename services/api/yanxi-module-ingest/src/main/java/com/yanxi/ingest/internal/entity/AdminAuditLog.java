package com.yanxi.ingest.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 后台审计（op_admin_audit_log，计划书 16.3）：全部后台写操作留痕。 */
@Getter
@Setter
@TableName("op_admin_audit_log")
public class AdminAuditLog {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long operatorId;

    private String action;

    private String entityType;

    private Long entityId;

    private String beforeData;

    private String afterData;

    private String reason;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
