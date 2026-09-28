-- SyncScenarioIT 专用（sync 模块 classpath 不含其他模块迁移——模块边界）；
-- 仅建同步协议触及的三张外部表最小形态（生产形态由 V500/501 定义，本文件不进生产迁移链）
CREATE TABLE IF NOT EXISTS gr_attempt (
    id              BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid            CHAR(64)    NOT NULL,
    user_id         BIGINT      NOT NULL,
    question_id     BIGINT      NOT NULL,
    session_id      BIGINT      NOT NULL DEFAULT 0,
    instance_id     BIGINT      NOT NULL DEFAULT 0,
    answer          TEXT        NULL,
    result          VARCHAR(20) NOT NULL DEFAULT 'UNGRADED',
    score_awarded   DECIMAL(5,1) NOT NULL DEFAULT 0,
    max_score       DECIMAL(5,1) NOT NULL DEFAULT 0,
    time_spent_ms   INT         NULL,
    hint_used_count INT         NOT NULL DEFAULT 0,
    graded_by       VARCHAR(20) NOT NULL DEFAULT 'RULE',
    detail          JSON        NULL,
    created_at      DATETIME(3) NOT NULL
);

CREATE TABLE IF NOT EXISTS pr_session (
    id                BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid              CHAR(64)    NOT NULL,
    user_id           BIGINT      NOT NULL,
    mode              VARCHAR(20) NOT NULL,
    status            VARCHAR(20) NOT NULL,
    config_snapshot   JSON        NULL,
    question_ids      JSON        NULL,
    client_session_key VARCHAR(64) NULL,
    created_at        DATETIME(3) NOT NULL,
    updated_at        DATETIME(3) NOT NULL,
    CONSTRAINT uq_session_client_key UNIQUE (user_id, client_session_key)
);

CREATE TABLE IF NOT EXISTS sys_user_favorite (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    question_id BIGINT     NOT NULL,
    group_name VARCHAR(64) NULL,
    created_at DATETIME(3) NOT NULL,
    deleted_at DATETIME(3) NULL,
    CONSTRAINT uq_favorite UNIQUE (user_id, question_id)
);

CREATE TABLE IF NOT EXISTS qb_question (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    publish_status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    origin VARCHAR(20) NOT NULL DEFAULT 'REAL_EXAM'
);
