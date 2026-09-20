-- ============================================================
-- V100 · user 模块：账号与刷新令牌（计划书 35.3 / 39 章）
-- 约定：表名单数 snake_case；雪花 ID；审计列 DATETIME(3)；无软删（状态字段）
-- ============================================================

CREATE TABLE sys_user (
    id            BIGINT       NOT NULL COMMENT '雪花 ID',
    uuid          CHAR(36)     NOT NULL COMMENT '对外引用',
    email         VARCHAR(254) NOT NULL COMMENT '登录邮箱',
    phone         VARCHAR(32)  NULL COMMENT '手机号（短信通道 Deferred D8）',
    password_hash VARCHAR(512) NOT NULL COMMENT 'Argon2id',
    nickname      VARCHAR(64)  NOT NULL,
    role          VARCHAR(32)  NOT NULL DEFAULT 'USER' COMMENT 'USER/REVIEWER/ADMIN/SUPER_ADMIN',
    status        VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/BLOCKED',
    registered_at DATETIME(3)  NOT NULL,
    last_login_at DATETIME(3)  NULL,
    created_at    DATETIME(3)  NOT NULL,
    updated_at    DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_uuid (uuid),
    UNIQUE KEY uk_sys_user_email (email),
    UNIQUE KEY uk_sys_user_phone (phone)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='用户';

CREATE TABLE sys_refresh_token (
    id           BIGINT      NOT NULL,
    user_id      BIGINT      NOT NULL,
    token_hash   CHAR(64)    NOT NULL COMMENT 'SHA-256 hex（原文不落库）',
    device_id    VARCHAR(64) NULL COMMENT '设备标识（P13 同步前仅记录）',
    expires_at   DATETIME(3) NOT NULL,
    revoked_at   DATETIME(3) NULL,
    rotated_to_id BIGINT     NULL COMMENT '轮换链：旧 token 指向新 token',
    created_at   DATETIME(3) NOT NULL,
    updated_at   DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_refresh_token_hash (token_hash),
    INDEX ix_sys_refresh_token_user (user_id),
    CONSTRAINT fk_sys_refresh_token_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='轮换式刷新令牌';
