package com.yanxi.taxonomy.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 闭包表行（tax_knowledge_path，计划书 7.1/12 章）。 */
@Getter
@Setter
@TableName("tax_knowledge_path")
public class KnowledgePath {

    @TableId(type = IdType.ASSIGN_ID)
    private Long ancestorId;

    private Long descendantId;

    private Integer depth;
}
