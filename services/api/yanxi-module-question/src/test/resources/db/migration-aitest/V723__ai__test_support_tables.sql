-- AiAssistDegradationIT 专用（question 测试 classpath 不含 ingest/practice 迁移目录——模块边界）；
-- 仅建本 IT 需要的三表（生产形态由 V701/V720 定义，本文件不进生产迁移链）
CREATE TABLE IF NOT EXISTS op_config (
    cfg_key     VARCHAR(64)  NOT NULL PRIMARY KEY,
    cfg_value   VARCHAR(255) NOT NULL,
    description VARCHAR(255) NULL,
    updated_at  DATETIME(3)  NOT NULL
);

CREATE TABLE IF NOT EXISTS ai_call_log (
    id              BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    purpose         VARCHAR(64) NOT NULL,
    provider        VARCHAR(32) NOT NULL,
    model           VARCHAR(64) NOT NULL,
    in_tokens       INT         NULL,
    out_tokens      INT         NULL,
    cost_est_cents  INT         NOT NULL DEFAULT 0,
    latency_ms      INT         NULL,
    status          VARCHAR(20) NOT NULL,
    attempt         INT         NULL,
    error           VARCHAR(500) NULL,
    request_hash    VARCHAR(80) NULL,
    user_id         BIGINT      NULL,
    created_at      DATETIME(3) NOT NULL
);

CREATE TABLE IF NOT EXISTS prompt_template (
    id          BIGINT       NOT NULL PRIMARY KEY,
    purpose     VARCHAR(64)  NOT NULL,
    version     INT          NOT NULL,
    template    TEXT         NOT NULL,
    variables   JSON         NULL,
    eval_score  DECIMAL(5,4) NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    created_by  BIGINT       NULL,
    created_at  DATETIME(3)  NOT NULL
);
