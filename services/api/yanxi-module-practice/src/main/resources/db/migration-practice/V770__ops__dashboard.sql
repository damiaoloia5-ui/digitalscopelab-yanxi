-- P14 运营后台强化（48.P14 / 26.3）：公告 + flag 灰度规则 + 运营告警
CREATE TABLE op_announcement (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    title       VARCHAR(200) NOT NULL,
    body        VARCHAR(4000) NOT NULL,
    level       VARCHAR(16)  NOT NULL DEFAULT 'INFO' COMMENT 'INFO/WARNING/CRITICAL',
    audience    VARCHAR(20)  NOT NULL DEFAULT 'ALL' COMMENT 'ALL/ADMIN/REVIEWER',
    starts_at   DATETIME(3)  NOT NULL,
    ends_at     DATETIME(3)  NULL,
    published   TINYINT(1)   NOT NULL DEFAULT 0,
    created_by  BIGINT       NULL,
    created_at  DATETIME(3)  NOT NULL,
    INDEX ix_announce_window (published, starts_at, ends_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '公告（48.P14：运营操作全部后台完成）';

-- op_config 已有 updated_by（V770 前身加过）——补灰度规则两列
ALTER TABLE op_config
    ADD COLUMN rule_type VARCHAR(20) NOT NULL DEFAULT 'SIMPLE' COMMENT 'SIMPLE/USER_PERCENT（P14 灰度）',
    ADD COLUMN rule_value VARCHAR(500) NULL COMMENT 'USER_WHITELIST=id,... 或 PERCENT=20';

CREATE TABLE op_alert (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    kind        VARCHAR(40) NOT NULL COMMENT 'AI_BUDGET/REVIEW_BACKLOG/GATE_FAIL_RATE/PIPELINE_STUCK',
    detail      VARCHAR(500) NOT NULL,
    severity    VARCHAR(10) NOT NULL DEFAULT 'WARN' COMMENT 'WARN/CRITICAL',
    status      VARCHAR(10) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/ACKED',
    created_at  DATETIME(3) NOT NULL,
    INDEX ix_alert_status (status, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '运营告警（Dashboard 聚合源）';
