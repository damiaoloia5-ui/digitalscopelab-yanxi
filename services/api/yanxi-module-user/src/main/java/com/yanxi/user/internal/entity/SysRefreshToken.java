package com.yanxi.user.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 轮换式刷新令牌（sys_refresh_token，计划书 39.1）：原文不落库，仅存 SHA-256。 */
@Getter
@Setter
@TableName("sys_refresh_token")
public class SysRefreshToken {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long userId;

    private String tokenHash;

    private String deviceId;

    private LocalDateTime expiresAt;

    private LocalDateTime revokedAt;

    private Long rotatedToId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /** 瞬态：令牌原文仅用于本次响应返回，绝不持久化/记日志。 */
    @TableField(exist = false)
    private String rawForResponse;
}
