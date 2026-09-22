-- P8 AI Model Gateway 表族（计划书 23.4/23.5；ai-* 族在 ingest 迁移目录，与管线任务表同域）
-- D1（LLM 厂商选型）未决：默认路由全部指向 mock（零外呼）；厂商接入后改本表即可切换

CREATE TABLE ai_model_route (
    id                 BIGINT       NOT NULL PRIMARY KEY,
    purpose            VARCHAR(64)  NOT NULL COMMENT '用途路由键（23.2 白名单：ANNOTATE_KP/LEARN_EXPLAIN/...）',
    provider           VARCHAR(32)  NOT NULL COMMENT 'mock / openai-compat（厂商适配器注册名）',
    model              VARCHAR(64)  NOT NULL,
    temperature        DECIMAL(3,2) NULL,
    max_output_tokens  INT          NULL,
    daily_budget_cents INT          NULL COMMENT '按用途日预算（分）；NULL=不限',
    cache_ttl_seconds  INT          NOT NULL DEFAULT 0 COMMENT 'request_hash 幂等缓存 TTL',
    fallback_provider  VARCHAR(32)  NULL COMMENT '降级链：主 provider 失败后的兜底',
    is_active          TINYINT(1)   NOT NULL DEFAULT 1,
    created_at         DATETIME(3)  NOT NULL,
    updated_at         DATETIME(3)  NOT NULL,
    CONSTRAINT uq_route_purpose UNIQUE (purpose)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '模型路由（一处换模型、一处控成本）';

-- 调用日志（成本看板数据源；与 ai_call_log 23.4 字段对齐）
CREATE TABLE ai_call_log (
    id              BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    purpose         VARCHAR(64) NOT NULL,
    provider        VARCHAR(32) NOT NULL,
    model           VARCHAR(64) NOT NULL,
    in_tokens       INT         NULL,
    out_tokens      INT         NULL,
    cost_est_cents  INT         NOT NULL DEFAULT 0 COMMENT '成本估算（分）——厂商接入后按单价表',
    latency_ms      INT         NULL,
    status          VARCHAR(20) NOT NULL COMMENT 'OK/CACHE_HIT/SCHEMA_INVALID/PROVIDER_ERROR/FALLBACK',
    attempt         INT         NULL,
    error           VARCHAR(500) NULL,
    request_hash    VARCHAR(80) NULL,
    user_id         BIGINT      NULL COMMENT '用户配额核算（23.4 用户日配额）',
    created_at      DATETIME(3) NOT NULL,
    INDEX ix_call_purpose_day (purpose, created_at),
    INDEX ix_call_user_day (user_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT 'AI 调用账本（全部调用记录——审计/成本/降级可追溯）';

-- Prompt 模板版本化（23.5：业务只引用 purpose+version，不内联大段 prompt）
CREATE TABLE prompt_template (
    id          BIGINT       NOT NULL PRIMARY KEY,
    purpose     VARCHAR(64)  NOT NULL,
    version     INT          NOT NULL,
    template    TEXT         NOT NULL,
    variables   JSON         NULL COMMENT '变量白名单（模板占位符声明）',
    eval_score  DECIMAL(5,4) NULL COMMENT '对应评测集得分（上线门槛 45 章）',
    status      VARCHAR(20)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/ACTIVE/RETIRED',
    created_by  BIGINT       NULL,
    created_at  DATETIME(3)  NOT NULL,
    CONSTRAINT uq_prompt_purpose_version UNIQUE (purpose, version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
