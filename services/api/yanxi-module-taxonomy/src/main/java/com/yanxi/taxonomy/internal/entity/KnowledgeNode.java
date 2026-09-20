package com.yanxi.taxonomy.internal.entity;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;

import lombok.Getter;
import lombok.Setter;

/**
 * 统一知识树节点（tax_knowledge_node，计划书 12 章）：
 * SUBJECT/DISCIPLINE/CHAPTER/KNOWLEDGE_POINT 单表自关联；查询走闭包表。
 */
@Getter
@Setter
@TableName(value = "tax_knowledge_node", autoResultMap = true)
public class KnowledgeNode {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long parentId;

    private String nodeType;

    private String name;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> alias;

    private String description;

    private Integer sortOrder;

    private String status;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> metadata;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    public static final String SUBJECT = "SUBJECT";

    public static final String DISCIPLINE = "DISCIPLINE";

    public static final String CHAPTER = "CHAPTER";

    public static final String KNOWLEDGE_POINT = "KNOWLEDGE_POINT";
}
