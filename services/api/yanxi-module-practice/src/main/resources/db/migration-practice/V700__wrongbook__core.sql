-- P6 错题系统 + 学习记录基础（计划书 20/21/35.5 章）

-- 错题档案（不是错题列表——错误档案：错误次数/类型/SM-2 状态/最近 attempt 引用）
CREATE TABLE wb_entry (
    id                BIGINT       NOT NULL PRIMARY KEY,
    user_id           BIGINT       NOT NULL,
    question_id       BIGINT       NOT NULL,
    wrong_count       INT          NOT NULL DEFAULT 1,
    consecutive_wrong INT          NOT NULL DEFAULT 1,
    first_wrong_at    DATETIME(3)  NOT NULL,
    last_wrong_at     DATETIME(3)  NOT NULL,
    error_types       JSON         NULL COMMENT '概念/计算/审题/记忆/方法/步骤遗漏/粗心/时间不足（用户自评+规则推断）',
    status            VARCHAR(20)  NOT NULL DEFAULT 'UNMASTERED' COMMENT 'UNMASTERED/MASTERED（复发回归）',
    sm_ef             DECIMAL(4,2) NOT NULL DEFAULT 2.50,
    sm_interval       INT          NOT NULL DEFAULT 1,
    sm_repetitions    INT          NOT NULL DEFAULT 0,
    next_review_at    DATETIME(3)  NULL COMMENT '今日待复习 = next_review_at <= now',
    latest_attempt_id BIGINT       NULL,
    created_at        DATETIME(3)  NOT NULL,
    updated_at        DATETIME(3)  NOT NULL,
    CONSTRAINT uq_wb_entry UNIQUE (user_id, question_id),
    INDEX ix_wb_user_review (user_id, next_review_at),
    INDEX ix_wb_user_status (user_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- SM-2 复习日志（quality 0-5 + 间隔前后）
CREATE TABLE wb_review_log (
    id              BIGINT       NOT NULL PRIMARY KEY,
    entry_id        BIGINT       NOT NULL,
    attempt_id      BIGINT       NULL,
    quality         INT          NOT NULL COMMENT '0-5（20.3 映射）',
    interval_before INT          NULL,
    interval_after  INT          NULL,
    created_at      DATETIME(3)  NOT NULL,
    INDEX ix_wbrl_entry (entry_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- KP 掌握度（P6 规则版物化：正确率+错误次数排序；P10 完整版带衰减公式）
CREATE TABLE pf_kp_mastery (
    user_id         BIGINT       NOT NULL,
    kp_node_id      BIGINT       NOT NULL,
    mastery_raw     DECIMAL(6,4) NOT NULL DEFAULT 0,
    mastery_display INT          NOT NULL DEFAULT 0 COMMENT '0-100 展示分',
    sample_count    INT          NOT NULL DEFAULT 0,
    correct_count   INT          NOT NULL DEFAULT 0,
    components      JSON         NULL,
    last_attempt_at DATETIME(3)  NULL,
    updated_at      DATETIME(3)  NOT NULL,
    PRIMARY KEY (user_id, kp_node_id),
    INDEX ix_mastery_user_display (user_id, mastery_display)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 每日统计（学习数据页 v1 数据源）
CREATE TABLE pf_daily_stat (
    user_id          BIGINT       NOT NULL,
    stat_date        DATE         NOT NULL,
    questions_count  INT          NOT NULL DEFAULT 0,
    correct_count    INT          NOT NULL DEFAULT 0,
    study_ms         BIGINT       NOT NULL DEFAULT 0,
    by_discipline    JSON         NULL,
    PRIMARY KEY (user_id, stat_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
