-- P2 采集：管线运行与阶段（计划书 14.2 阶段化状态机；可断点续跑/单阶段重跑/幂等）

CREATE TABLE ai_pipeline_run (
    id              BIGINT      NOT NULL PRIMARY KEY,
    uuid            CHAR(36)    NOT NULL,
    asset_id        BIGINT      NOT NULL,
    paper_id        BIGINT      NULL COMMENT 'REVIEW_PREP 前允许为空',
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/COMPLETED/PARTIAL_FAILED/NEEDS_MANUAL/CANCELLED',
    current_stage   VARCHAR(30) NULL,
    engine_versions JSON        NULL,
    params          JSON        NULL,
    error           VARCHAR(2000) NULL,
    created_by      BIGINT      NULL,
    started_at      DATETIME(3) NULL,
    finished_at     DATETIME(3) NULL,
    created_at      DATETIME(3) NOT NULL,
    updated_at      DATETIME(3) NOT NULL,
    CONSTRAINT uq_run_uuid UNIQUE (uuid),
    INDEX ix_run_status (status),
    INDEX ix_run_asset (asset_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE ai_pipeline_stage (
    id             BIGINT       NOT NULL PRIMARY KEY,
    run_id         BIGINT       NOT NULL,
    stage_code     VARCHAR(30)  NOT NULL COMMENT 'INGEST/PREPROCESS/LAYOUT/OCR/FORMULA/STRUCTURE/QUESTION_SPLIT/ANSWER_EXTRACT/ANSWER_MATCH/ANNOTATION/QUALITY_CHECK/REVIEW_PREP',
    attempt        INT          NOT NULL DEFAULT 1,
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/SUCCEEDED/FAILED/NEEDS_MANUAL/SKIPPED',
    engine         VARCHAR(100) NULL,
    engine_version VARCHAR(50)  NULL,
    params         JSON         NULL,
    artifact_keys  JSON         NULL COMMENT 'MinIO 对象键列表（中间产物）',
    error          VARCHAR(2000) NULL,
    seconds        DECIMAL(8,2) NULL,
    started_at     DATETIME(3)  NULL,
    finished_at    DATETIME(3)  NULL,
    created_at     DATETIME(3)  NOT NULL,
    updated_at     DATETIME(3)  NOT NULL,
    CONSTRAINT uq_stage_attempt UNIQUE (run_id, stage_code, attempt),
    INDEX ix_stage_run (run_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 公式候选（15.1 四件套：LaTeX + 原图 + OCR 原文 + 校验状态；KaTeX 通过≠正确）
CREATE TABLE ai_formula_candidate (
    id               BIGINT       NOT NULL PRIMARY KEY,
    run_id           BIGINT       NOT NULL,
    page             INT          NOT NULL,
    bbox             JSON         NOT NULL,
    crop_key         VARCHAR(500) NOT NULL COMMENT '原始截图（对象存储）',
    latex_raw        TEXT         NULL,
    latex_normalized TEXT         NULL,
    katex_ok         TINYINT      NULL,
    katex_error      VARCHAR(500) NULL,
    confidence       DECIMAL(5,4) NULL,
    status           VARCHAR(20)  NOT NULL DEFAULT 'CANDIDATE' COMMENT 'CANDIDATE/CONFIRMED/REJECTED/FALLBACK_IMAGE',
    question_id      BIGINT       NULL,
    created_at       DATETIME(3)  NOT NULL,
    updated_at       DATETIME(3)  NOT NULL,
    INDEX ix_formula_run (run_id),
    INDEX ix_formula_status (status),
    INDEX ix_formula_question (question_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 任务投递（API → Redis Stream → worker；幂等与重试的账本）
CREATE TABLE ai_task (
    id         BIGINT       NOT NULL PRIMARY KEY,
    task_type  VARCHAR(30)  NOT NULL COMMENT 'PIPELINE_RUN / STAGE_RETRY',
    payload    JSON         NOT NULL,
    status     VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/DISPATCHED/DONE/FAILED',
    run_id     BIGINT       NULL,
    stage_id   BIGINT       NULL,
    created_at DATETIME(3)  NOT NULL,
    updated_at DATETIME(3)  NOT NULL,
    INDEX ix_task_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
