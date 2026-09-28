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

CREATE TABLE IF NOT EXISTS ai_review_task (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    type VARCHAR(40) NOT NULL DEFAULT '',
    priority INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL
);

CREATE TABLE gr_subjective_review (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    status VARCHAR(20) NOT NULL
);

CREATE TABLE qb_formula (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    question_id BIGINT NOT NULL,
    latex TEXT NULL,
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
    origin VARCHAR(20) NOT NULL DEFAULT 'REAL_EXAM',
    question_type_id BIGINT NULL,
    kp_primary_id BIGINT NULL,
    stem_text VARCHAR(2000) NULL,
    source_page INT NULL,
    source_bbox JSON NULL
);

CREATE TABLE IF NOT EXISTS tax_question_pattern_link (
    question_id BIGINT NOT NULL,
    pattern_id BIGINT NOT NULL,
    is_primary TINYINT(1) NOT NULL DEFAULT 0,
    confidence DECIMAL(4,3) NULL,
    source VARCHAR(16) NOT NULL DEFAULT 'HUMAN',
    verified TINYINT(1) NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (question_id, pattern_id)
);


CREATE TABLE IF NOT EXISTS qb_paper (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    scheme_id BIGINT NULL,
    year INT NOT NULL
);

CREATE TABLE IF NOT EXISTS qb_paper_question (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    paper_id BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    sort_order INT NOT NULL
);

CREATE TABLE IF NOT EXISTS tax_knowledge_node (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(191) NOT NULL,
    node_type VARCHAR(32) NOT NULL
);

CREATE TABLE IF NOT EXISTS qb_question_kp (
    question_id BIGINT NOT NULL,
    kp_node_id BIGINT NOT NULL,
    is_primary TINYINT(1) NOT NULL DEFAULT 0,
    confidence DECIMAL(4,3) NULL,
    source VARCHAR(16) NOT NULL DEFAULT 'HUMAN',
    verified TINYINT(1) NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (question_id, kp_node_id)
);

CREATE TABLE IF NOT EXISTS tax_question_pattern (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(191) NOT NULL
);

CREATE TABLE IF NOT EXISTS tax_question_pattern_link (
    question_id BIGINT NOT NULL,
    pattern_id BIGINT NOT NULL,
    is_primary TINYINT(1) NOT NULL DEFAULT 0,
    confidence DECIMAL(4,3) NULL,
    source VARCHAR(16) NOT NULL DEFAULT 'HUMAN',
    verified TINYINT(1) NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (question_id, pattern_id)
);

CREATE TABLE IF NOT EXISTS qb_question_content (
    question_id BIGINT NOT NULL PRIMARY KEY,
    options JSON NULL,
    answer JSON NULL
);

CREATE TABLE IF NOT EXISTS ai_review_task (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    type VARCHAR(40) NOT NULL,
    priority INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL
);

-- V1 首建即含全部列（MySQL ALTER 无 IF NOT EXISTS）——kp/stem/page/bbox 直接入 CREATE

CREATE TABLE IF NOT EXISTS tax_question_type (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(191) NOT NULL
);

CREATE TABLE IF NOT EXISTS op_admin_audit_log (
    id BIGINT NOT NULL PRIMARY KEY,
    operator_id BIGINT NOT NULL,
    action VARCHAR(64) NOT NULL,
    entity_type VARCHAR(32) NOT NULL,
    entity_id VARCHAR(128) NULL,
    before_data JSON NULL,
    after_data JSON NULL,
    reason VARCHAR(500) NULL,
    created_at DATETIME(3) NOT NULL
);
