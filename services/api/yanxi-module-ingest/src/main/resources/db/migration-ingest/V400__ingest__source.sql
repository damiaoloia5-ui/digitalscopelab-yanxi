-- P2 采集：来源登记与物理文件（计划书 10/35.2；qb_ 前缀）
-- 无来源文件禁止进入流水线（入口红线）。

CREATE TABLE qb_source (
    id                  BIGINT       NOT NULL PRIMARY KEY,
    name                VARCHAR(200) NOT NULL,
    url                 VARCHAR(1000) NULL,
    type                VARCHAR(20)  NOT NULL COMMENT 'URL / UPLOAD',
    credibility         VARCHAR(20)  NOT NULL DEFAULT 'UNKNOWN' COMMENT 'OFFICIAL/AUTHORITATIVE/THIRD_PARTY/UNKNOWN',
    license_status      VARCHAR(20)  NOT NULL DEFAULT 'UNKNOWN' COMMENT 'PUBLIC_DOMAIN/LICENSED/FAIR_USE_TBD/RESTRICTED/UNKNOWN',
    authorization_note  VARCHAR(1000) NULL,
    publishable         TINYINT      NOT NULL DEFAULT 0,
    note                VARCHAR(1000) NULL,
    created_by          BIGINT       NULL,
    created_at          DATETIME(3)  NOT NULL,
    updated_at          DATETIME(3)  NOT NULL,
    INDEX ix_source_publishable (publishable)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE qb_source_asset (
    id           BIGINT        NOT NULL PRIMARY KEY,
    source_id    BIGINT        NOT NULL,
    file_type    VARCHAR(20)   NOT NULL COMMENT 'PDF / IMAGE / DOC / ANSWER_SHEET',
    storage_key  VARCHAR(500)  NOT NULL,
    sha256       CHAR(64)      NOT NULL,
    mime         VARCHAR(100)  NOT NULL,
    size_bytes   BIGINT        NOT NULL,
    page_count   INT           NULL COMMENT '由 worker INGEST 阶段回填',
    uploaded_by  BIGINT        NULL,
    remark       VARCHAR(500)  NULL,
    created_at   DATETIME(3)   NOT NULL,
    updated_at   DATETIME(3)   NOT NULL,
    CONSTRAINT uq_asset_sha256 UNIQUE (sha256),
    INDEX ix_asset_source (source_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 同一物理文件的多个来源证据（sha256 去重复用 asset，不复制对象）
CREATE TABLE qb_source_asset_evidence (
    id         BIGINT       NOT NULL PRIMARY KEY,
    asset_id   BIGINT       NOT NULL,
    source_id  BIGINT       NOT NULL,
    note       VARCHAR(500) NULL,
    created_at DATETIME(3)  NOT NULL,
    CONSTRAINT uq_evidence UNIQUE (asset_id, source_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
