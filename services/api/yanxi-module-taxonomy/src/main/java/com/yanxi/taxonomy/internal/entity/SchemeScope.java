package com.yanxi.taxonomy.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 方案版本范围根（tax_scheme_scope）：节点在范围内 ⇔ 某根 ∈ 其祖先 ∪ 自身。 */
@Getter
@Setter
@TableName(value = "tax_scheme_scope", autoResultMap = true)
public class SchemeScope {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long schemeVersionId;

    private Long nodeId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
