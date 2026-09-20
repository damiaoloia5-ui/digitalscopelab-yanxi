-- ============================================================
-- V200 · taxonomy 模块：考试/方案/版本/Scope/知识树闭包表/题型/考法
-- （计划书 7-13 / 35.1 章）
-- 层级：exam → scheme → (subject → discipline → chapter → knowledge_point)
-- 闭包表：tax_knowledge_path(ancestor, descendant, depth)
-- Scope 语义：节点在方案版本范围内 ⇔ 存在 scope 根 r ∈ ancestors(node) ∪ {node}
--   —— 排除某子树 = 不登记其根（数二不含概率论是数据，不是代码）
-- ============================================================

CREATE TABLE tax_exam (
    id          BIGINT       NOT NULL,
    code        VARCHAR(64)  NOT NULL COMMENT '如 MATH / CS_408',
    name        VARCHAR(128) NOT NULL,
    description VARCHAR(512) NULL,
    status      VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at  DATETIME(3)  NOT NULL,
    updated_at  DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tax_exam_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='考试';

-- 先建 scheme（current_version_id 外键因循环依赖延后补齐）
CREATE TABLE tax_exam_scheme (
    id                 BIGINT       NOT NULL,
    exam_id            BIGINT       NOT NULL,
    code               VARCHAR(64)  NOT NULL COMMENT '如 MATH_2 / CS_408_STD',
    name               VARCHAR(128) NOT NULL,
    description        VARCHAR(512) NULL,
    current_version_id BIGINT       NULL,
    status             VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at         DATETIME(3)  NOT NULL,
    updated_at         DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tax_scheme_exam_code (exam_id, code),
    CONSTRAINT fk_tax_scheme_exam FOREIGN KEY (exam_id) REFERENCES tax_exam (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='考试方案（数一/数二/408-STD…）';

CREATE TABLE tax_exam_scheme_version (
    id         BIGINT       NOT NULL,
    scheme_id  BIGINT       NOT NULL,
    name       VARCHAR(128) NOT NULL COMMENT '如 2024 大纲',
    year_from  INT          NOT NULL,
    year_to    INT          NULL,
    note       VARCHAR(512) NULL,
    status     VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(3)  NOT NULL,
    updated_at DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    INDEX ix_tax_scheme_version_scheme (scheme_id),
    CONSTRAINT fk_tax_scheme_version_scheme FOREIGN KEY (scheme_id) REFERENCES tax_exam_scheme (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='方案版本（大纲年度化）';

-- 循环依赖（scheme.current_version_id ↔ version.scheme_id）建表后补外键
ALTER TABLE tax_exam_scheme
    ADD CONSTRAINT fk_tax_scheme_current_version
    FOREIGN KEY (current_version_id) REFERENCES tax_exam_scheme_version (id);

CREATE TABLE tax_knowledge_node (
    id          BIGINT       NOT NULL,
    parent_id   BIGINT       NULL,
    node_type   VARCHAR(32)  NOT NULL COMMENT 'SUBJECT/DISCIPLINE/CHAPTER/KNOWLEDGE_POINT',
    name        VARCHAR(191) NOT NULL,
    alias       JSON         NULL COMMENT '同义词数组',
    description VARCHAR(1024) NULL,
    sort_order  INT          NOT NULL DEFAULT 0,
    status      VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DEPRECATED（软废弃）',
    metadata    JSON         NULL,
    created_at  DATETIME(3)  NOT NULL,
    updated_at  DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    INDEX ix_tax_node_parent (parent_id),
    INDEX ix_tax_node_type (node_type),
    CONSTRAINT fk_tax_node_parent FOREIGN KEY (parent_id) REFERENCES tax_knowledge_node (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='统一知识树节点';

CREATE TABLE tax_knowledge_path (
    ancestor_id   BIGINT NOT NULL,
    descendant_id BIGINT NOT NULL,
    depth         INT    NOT NULL COMMENT '0=自身',
    PRIMARY KEY (ancestor_id, descendant_id),
    INDEX ix_tax_path_descendant (descendant_id),
    INDEX ix_tax_path_ancestor_depth (ancestor_id, depth),
    CONSTRAINT fk_tax_path_ancestor FOREIGN KEY (ancestor_id) REFERENCES tax_knowledge_node (id),
    CONSTRAINT fk_tax_path_descendant FOREIGN KEY (descendant_id) REFERENCES tax_knowledge_node (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='知识树闭包表';

CREATE TABLE tax_scheme_scope (
    id                BIGINT      NOT NULL,
    scheme_version_id BIGINT      NOT NULL,
    node_id           BIGINT      NOT NULL COMMENT '包含的子树根',
    created_at        DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tax_scope_version_node (scheme_version_id, node_id),
    INDEX ix_tax_scope_node (node_id),
    CONSTRAINT fk_tax_scope_version FOREIGN KEY (scheme_version_id) REFERENCES tax_exam_scheme_version (id),
    CONSTRAINT fk_tax_scope_node FOREIGN KEY (node_id) REFERENCES tax_knowledge_node (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='方案版本范围（子树根集合）';

CREATE TABLE tax_question_type (
    id            BIGINT       NOT NULL,
    code          VARCHAR(64)  NOT NULL COMMENT 'SINGLE_CHOICE/…',
    name          VARCHAR(128) NOT NULL,
    answer_schema JSON         NULL COMMENT '答案 JSON Schema 描述',
    grading_route VARCHAR(64)  NOT NULL DEFAULT 'RULE' COMMENT 'RULE/ALIAS_L3/RUBRIC',
    sort_order    INT          NOT NULL DEFAULT 0,
    status        VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at    DATETIME(3)  NOT NULL,
    updated_at    DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tax_question_type_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='题型字典';

CREATE TABLE tax_question_pattern (
    id                 BIGINT        NOT NULL,
    discipline_node_id BIGINT        NOT NULL COMMENT '锚点：学科或章节节点',
    slug               VARCHAR(128)  NOT NULL,
    name               VARCHAR(191)  NOT NULL,
    description        VARCHAR(1024) NULL COMMENT '考法定义/识别特征',
    solution_model     JSON          NULL COMMENT '解法模型（步骤序列）',
    common_traps       JSON          NULL COMMENT '常见错误',
    typical_difficulty VARCHAR(32)   NULL,
    status             VARCHAR(32)   NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/ACTIVE/DEPRECATED',
    created_at         DATETIME(3)   NOT NULL,
    updated_at         DATETIME(3)   NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tax_pattern_slug (slug),
    INDEX ix_tax_pattern_discipline (discipline_node_id),
    CONSTRAINT fk_tax_pattern_discipline FOREIGN KEY (discipline_node_id) REFERENCES tax_knowledge_node (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='考法模型（P1 建表 / P4 治理）';
