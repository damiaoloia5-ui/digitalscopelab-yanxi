package com.yanxi.user.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 用户（sys_user，计划书 35.3）。密码仅存 Argon2id 哈希。 */
@Getter
@Setter
@TableName("sys_user")
public class SysUser {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String uuid;

    private String email;

    private String phone;

    private String passwordHash;

    private String nickname;

    /** 头像对象键（MinIO；空=未设置，客户端回落首字圆标）。 */
    private String avatarObjectKey;

    /** 备考科目（tax_exam_scheme.id 数组的 JSON 文本；空=未选科，双端回退全部科目）。 */
    private String targetSchemeIds;

    private String role;

    private String status;

    private LocalDateTime registeredAt;

    private LocalDateTime lastLoginAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
