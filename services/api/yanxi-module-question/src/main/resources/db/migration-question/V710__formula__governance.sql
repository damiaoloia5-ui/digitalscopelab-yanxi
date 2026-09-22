-- P7 公式治理（计划书 15.1/35 章）：候选（ai_formula_candidate）→ 治理公式库
-- 四件套：LaTeX 主 + MathML（可延迟）+ 原始截图 key + OCR 原始识别文本
CREATE TABLE qb_formula (
    id                BIGINT       NOT NULL PRIMARY KEY,
    question_id       BIGINT       NULL COMMENT '归属题（NULL=尚未关联，只有候选级治理）',
    candidate_id      BIGINT       NULL COMMENT '来源候选（ai_formula_candidate.id，溯源）',
    latex             TEXT         NOT NULL,
    mathml            TEXT         NULL COMMENT '结构化格式（校验/无障碍，可延迟生成）',
    source_image_key  VARCHAR(500) NOT NULL COMMENT '原始截图（对象存储）',
    ocr_raw           TEXT         NULL COMMENT 'OCR 原始识别文本',
    status            VARCHAR(20)  NOT NULL DEFAULT 'SUSPECT' COMMENT 'VALIDATED/SUSPECT/FAILED（15.1）',
    confidence        DECIMAL(5,4) NULL COMMENT '综合置信（信号加权：KaTeX 可渲染 + raw/normalized 一致性 + 引擎置信）',
    signals           JSON         NULL COMMENT '各信号明细（可解释、可复核）',
    governed_by       BIGINT       NULL COMMENT '治理操作者（自动任务=NULL）',
    verdict_source    VARCHAR(20)  NOT NULL DEFAULT 'AUTO' COMMENT 'AUTO（信号初判）/HUMAN（人工裁决覆盖）',
    created_at        DATETIME(3)  NOT NULL,
    updated_at        DATETIME(3)  NOT NULL,
    INDEX ix_formula_question_status (question_id, status),
    INDEX ix_formula_status_updated (status, updated_at),
    CONSTRAINT uq_formula_candidate UNIQUE (candidate_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '公式治理库（VALIDATED 才可在现代排版独立展示；SUSPECT/FAILED 内嵌原图 15.4）';
