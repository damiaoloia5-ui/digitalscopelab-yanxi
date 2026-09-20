-- ============================================================
-- V300 · question 模块：题目/内容块/子题/知识点关联/附件/
--        试卷/section/编排/pattern 关联（计划书 11 / 35.2 章）
-- 红线：qb_question.origin NOT NULL（REAL_EXAM/DERIVED/AI_VARIANT/AI_GENERATED）
--      用户侧可见性查询必须强制 origin=REAL_EXAM AND publish_status='PUBLISHED'
-- 注：source_asset_id / paper.source_asset_id 溯源外键在 Phase 2 建 qb_source* 表后补
-- ============================================================

CREATE TABLE qb_question (
    id                      BIGINT       NOT NULL,
    uuid                    CHAR(36)     NOT NULL,
    origin                  VARCHAR(32)  NOT NULL COMMENT 'REAL_EXAM/DERIVED/AI_VARIANT/AI_GENERATED',
    variant_of_question_id  BIGINT       NULL COMMENT 'AI_VARIANT 必填母题',
    question_type_id        BIGINT       NOT NULL,
    difficulty              TINYINT      NULL COMMENT '1-5',
    difficulty_source       VARCHAR(16)  NULL COMMENT 'OFFICIAL/ESTIMATED',
    expected_seconds        INT          NULL,
    verification_status     VARCHAR(32)  NOT NULL DEFAULT 'RAW' COMMENT 'RAW/PARSED/AI_CHECKED/HUMAN_VERIFIED（16 章）',
    publish_status          VARCHAR(32)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PUBLISHED/ARCHIVED/BLOCKED',
    confidence              DECIMAL(4,3) NULL,
    option_shuffle_allowed  TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '洗牌总开关（默认禁用，19 章）',
    shuffle_rule            JSON         NULL,
    kp_primary_id           BIGINT       NULL,
    source_asset_id         BIGINT       NULL COMMENT 'P2 建表后补 FK',
    source_page             INT          NULL,
    source_bbox             JSON         NULL,
    original_content        LONGTEXT     NULL COMMENT '只读原始文本',
    stem_text               LONGTEXT     NULL COMMENT '检索用纯文本冗余',
    created_at              DATETIME(3)  NOT NULL,
    updated_at              DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_qb_question_uuid (uuid),
    INDEX ix_qb_question_origin_publish (origin, publish_status),
    INDEX ix_qb_question_type_difficulty (question_type_id, difficulty),
    INDEX ix_qb_question_kp_primary (kp_primary_id),
    CONSTRAINT fk_qb_question_type FOREIGN KEY (question_type_id) REFERENCES tax_question_type (id),
    CONSTRAINT fk_qb_question_variant_of FOREIGN KEY (variant_of_question_id) REFERENCES qb_question (id),
    CONSTRAINT fk_qb_question_kp_primary FOREIGN KEY (kp_primary_id) REFERENCES tax_knowledge_node (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='题目主表（窄）';

CREATE TABLE qb_question_content (
    question_id        BIGINT NOT NULL,
    content_blocks     JSON   NOT NULL COMMENT '题干内容块数组（11.2 章）',
    options            JSON   NULL COMMENT '[{key,blocks,shuffleGroup,positionLocked}]',
    answer             JSON   NULL COMMENT '按题型 schema；选择题 {correctKeys:[]}',
    explanation_blocks JSON   NULL COMMENT '解析块；选项引用用结构化 ref',
    original_options   JSON   NULL COMMENT '原始选项快照（只读）',
    updated_at         DATETIME(3) NOT NULL,
    PRIMARY KEY (question_id),
    CONSTRAINT fk_qb_content_question FOREIGN KEY (question_id) REFERENCES qb_question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='题目宽内容（1:1 分表）';

CREATE TABLE qb_sub_question (
    id               BIGINT       NOT NULL,
    question_id      BIGINT       NOT NULL,
    sort_order       INT          NOT NULL,
    question_no_text VARCHAR(64)  NULL COMMENT '如 (1)/(2)',
    content_blocks   JSON         NULL,
    answer           JSON         NULL,
    score            DECIMAL(5,1) NULL COMMENT '子题分值，合计=整题（审核校验）',
    created_at       DATETIME(3)  NOT NULL,
    updated_at       DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_qb_sub_question_order (question_id, sort_order),
    CONSTRAINT fk_qb_sub_question_question FOREIGN KEY (question_id) REFERENCES qb_question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='子题';

CREATE TABLE qb_question_kp (
    question_id BIGINT       NOT NULL,
    kp_node_id  BIGINT       NOT NULL,
    is_primary  TINYINT(1)   NOT NULL DEFAULT 0,
    confidence  DECIMAL(4,3) NULL,
    source      VARCHAR(16)  NOT NULL DEFAULT 'HUMAN' COMMENT 'HUMAN/AI/RULE',
    verified    TINYINT(1)   NOT NULL DEFAULT 0,
    created_at  DATETIME(3)  NOT NULL,
    PRIMARY KEY (question_id, kp_node_id),
    INDEX ix_qb_question_kp_node (kp_node_id, is_primary),
    CONSTRAINT fk_qb_kp_question FOREIGN KEY (question_id) REFERENCES qb_question (id),
    CONSTRAINT fk_qb_kp_node FOREIGN KEY (kp_node_id) REFERENCES tax_knowledge_node (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='题目-知识点多对多';

CREATE TABLE qb_attachment (
    id           BIGINT       NOT NULL,
    question_id  BIGINT       NOT NULL,
    kind         VARCHAR(32)  NOT NULL COMMENT 'STEM/SUB_STEM/OPTION/ORIGINAL_CROP/REDRAWN',
    storage_key  VARCHAR(512) NOT NULL,
    width        INT          NULL,
    height       INT          NULL,
    bbox         JSON         NULL,
    source_page  INT          NULL,
    created_at   DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    INDEX ix_qb_attachment_question (question_id),
    CONSTRAINT fk_qb_attachment_question FOREIGN KEY (question_id) REFERENCES qb_question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='题目附件/原图';

CREATE TABLE qb_paper (
    id                   BIGINT       NOT NULL,
    uuid                 CHAR(36)     NOT NULL,
    exam_id              BIGINT       NOT NULL,
    scheme_id            BIGINT       NOT NULL,
    scheme_version_id    BIGINT       NULL,
    year                 INT          NOT NULL,
    name                 VARCHAR(191) NOT NULL,
    source_asset_id      BIGINT       NULL COMMENT 'P2 建表后补 FK',
    page_from            INT          NULL,
    page_to              INT          NULL,
    structure_confirmed  TINYINT(1)   NOT NULL DEFAULT 0,
    status               VARCHAR(32)  NOT NULL DEFAULT 'DRAFT',
    created_at           DATETIME(3)  NOT NULL,
    updated_at           DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_qb_paper_uuid (uuid),
    INDEX ix_qb_paper_scheme_year (scheme_id, year),
    INDEX ix_qb_paper_exam (exam_id),
    CONSTRAINT fk_qb_paper_exam FOREIGN KEY (exam_id) REFERENCES tax_exam (id),
    CONSTRAINT fk_qb_paper_scheme FOREIGN KEY (scheme_id) REFERENCES tax_exam_scheme (id),
    CONSTRAINT fk_qb_paper_scheme_version FOREIGN KEY (scheme_version_id) REFERENCES tax_exam_scheme_version (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='试卷';

CREATE TABLE qb_paper_section (
    id               BIGINT       NOT NULL,
    paper_id         BIGINT       NOT NULL,
    sort_order       INT          NOT NULL,
    title            VARCHAR(191) NOT NULL COMMENT '如 一、单项选择题',
    question_type_id BIGINT       NULL,
    note             VARCHAR(512) NULL,
    created_at       DATETIME(3)  NOT NULL,
    updated_at       DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_qb_paper_section_order (paper_id, sort_order),
    CONSTRAINT fk_qb_paper_section_paper FOREIGN KEY (paper_id) REFERENCES qb_paper (id),
    CONSTRAINT fk_qb_paper_section_type FOREIGN KEY (question_type_id) REFERENCES tax_question_type (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='试卷 section';

CREATE TABLE qb_paper_question (
    id             BIGINT       NOT NULL,
    paper_id       BIGINT       NOT NULL,
    section_id     BIGINT       NULL,
    question_id    BIGINT       NOT NULL,
    sort_order     INT          NOT NULL COMMENT '卷内题号顺序',
    score          DECIMAL(5,1) NOT NULL COMMENT '整题分值',
    sub_score_sum  DECIMAL(5,1) NULL COMMENT '子题合计（审核校验=score）',
    created_at     DATETIME(3)  NOT NULL,
    updated_at     DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_qb_paper_question_order (paper_id, sort_order),
    INDEX ix_qb_paper_question_question (question_id),
    INDEX ix_qb_paper_question_section (section_id),
    CONSTRAINT fk_qb_pq_paper FOREIGN KEY (paper_id) REFERENCES qb_paper (id),
    CONSTRAINT fk_qb_pq_section FOREIGN KEY (section_id) REFERENCES qb_paper_section (id),
    CONSTRAINT fk_qb_pq_question FOREIGN KEY (question_id) REFERENCES qb_question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='卷内题目编排';

-- 跨模块关联表：逻辑上属 taxonomy（tax_ 前缀，35.1 章），FK 依赖 qb_question 故随本迁移创建
CREATE TABLE tax_question_pattern_link (
    question_id BIGINT       NOT NULL,
    pattern_id  BIGINT       NOT NULL,
    is_primary  TINYINT(1)   NOT NULL DEFAULT 0,
    confidence  DECIMAL(4,3) NULL,
    source      VARCHAR(16)  NOT NULL DEFAULT 'HUMAN',
    verified    TINYINT(1)   NOT NULL DEFAULT 0,
    created_at  DATETIME(3)  NOT NULL,
    PRIMARY KEY (question_id, pattern_id),
    INDEX ix_tax_pattern_link_pattern (pattern_id),
    CONSTRAINT fk_tax_pl_question FOREIGN KEY (question_id) REFERENCES qb_question (id),
    CONSTRAINT fk_tax_pl_pattern FOREIGN KEY (pattern_id) REFERENCES tax_question_pattern (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='题目-考法关联（P1 建表 / P4 治理）';
