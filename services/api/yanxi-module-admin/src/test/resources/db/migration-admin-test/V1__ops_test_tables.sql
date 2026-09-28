CREATE TABLE op_config (
    cfg_key     VARCHAR(64)  NOT NULL PRIMARY KEY,
    cfg_value   VARCHAR(255) NOT NULL,
    description VARCHAR(255) NULL,
    updated_at  DATETIME(3)  NOT NULL,
    updated_by  BIGINT       NULL,
    rule_type   VARCHAR(20)  NOT NULL DEFAULT 'SIMPLE',
    rule_value  VARCHAR(500) NULL
);

CREATE TABLE op_announcement (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    title       VARCHAR(200) NOT NULL,
    body        VARCHAR(4000) NOT NULL,
    level       VARCHAR(16)  NOT NULL DEFAULT 'INFO',
    audience    VARCHAR(20)  NOT NULL DEFAULT 'ALL',
    starts_at   DATETIME(3)  NOT NULL,
    ends_at     DATETIME(3)  NULL,
    published   TINYINT(1)   NOT NULL DEFAULT 0,
    created_by  BIGINT       NULL,
    created_at  DATETIME(3)  NOT NULL,
    INDEX ix_announce_window (published, starts_at, ends_at)
);

CREATE TABLE op_alert (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    kind        VARCHAR(40) NOT NULL,
    detail      VARCHAR(500) NOT NULL,
    severity    VARCHAR(10) NOT NULL DEFAULT 'WARN',
    status      VARCHAR(10) NOT NULL DEFAULT 'OPEN',
    created_at  DATETIME(3) NOT NULL,
    INDEX ix_alert_status (status, created_at)
);

CREATE TABLE op_feedback (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    kind        VARCHAR(20)  NOT NULL,
    content     VARCHAR(2000) NOT NULL,
    question_id BIGINT       NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    resolution  VARCHAR(1000) NULL,
    resolved_by BIGINT       NULL,
    resolved_at DATETIME(3)  NULL,
    created_at  DATETIME(3)  NOT NULL
);

CREATE TABLE sys_user (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(3) NOT NULL
);

CREATE TABLE gr_attempt (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    result VARCHAR(20) NOT NULL,
    created_at DATETIME(3) NOT NULL
);

CREATE TABLE ai_call_log (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    cost_est_cents INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL
);

CREATE TABLE ai_review_task (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    status VARCHAR(20) NOT NULL
);

CREATE TABLE gr_subjective_review (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    status VARCHAR(20) NOT NULL
);

CREATE TABLE qb_formula (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    status VARCHAR(20) NOT NULL
);

CREATE TABLE ai_pipeline_stage (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    stage_code VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    created_at DATETIME(3) NOT NULL
);

CREATE TABLE qb_question (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    publish_status VARCHAR(20) NOT NULL,
    verification_status VARCHAR(20) NOT NULL,
    kp_primary_id BIGINT NULL
);

CREATE TABLE tax_question_pattern_link (
    question_id BIGINT NOT NULL,
    pattern_id BIGINT NOT NULL,
    source VARCHAR(16) NOT NULL DEFAULT 'HUMAN',
    verified TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (question_id, pattern_id)
);
