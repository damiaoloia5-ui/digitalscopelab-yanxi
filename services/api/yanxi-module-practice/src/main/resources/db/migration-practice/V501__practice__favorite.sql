-- P3 收藏（计划书 35.3 sys_user_favorite）

CREATE TABLE sys_user_favorite (
    id          BIGINT       NOT NULL PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    question_id BIGINT       NOT NULL,
    group_name  VARCHAR(100) NULL,
    tags        JSON         NULL,
    created_at  DATETIME(3)  NOT NULL,
    deleted_at  DATETIME(3)  NULL COMMENT '软删（用户内容类）',
    CONSTRAINT uq_favorite UNIQUE (user_id, question_id),
    INDEX ix_favorite_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
