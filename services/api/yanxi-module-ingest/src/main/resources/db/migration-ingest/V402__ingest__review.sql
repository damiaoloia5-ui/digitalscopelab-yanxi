-- P2 采集：人工审核、答案冲突、修订与审计（计划书 16 章 / 10.3 / 28.2）

CREATE TABLE ai_review_task (
    id              BIGINT       NOT NULL PRIMARY KEY,
    run_id          BIGINT       NOT NULL,
    question_id     BIGINT       NULL,
    type            VARCHAR(30)  NOT NULL COMMENT 'QUESTION_REVIEW/QUESTION_SPLIT/ANSWER_MATCH/ANSWER_CONFLICT/FORMULA/QUALITY/STRUCTURE',
    priority        INT          NOT NULL DEFAULT 5 COMMENT '1 最高；答案冲突=1（14.4）',
    status          VARCHAR(20)  NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/IN_PROGRESS/APPROVED/REJECTED/BLOCKED/RESOLVED',
    assigned_to     BIGINT       NULL,
    payload         JSON         NULL COMMENT '如冲突证据组/切题候选区间',
    resolution      JSON         NULL,
    review_seconds  INT          NULL COMMENT '审核耗时（16 章：为流水线优化提供数据）',
    created_at      DATETIME(3)  NOT NULL,
    updated_at      DATETIME(3)  NOT NULL,
    resolved_at     DATETIME(3)  NULL,
    resolved_by     BIGINT       NULL,
    INDEX ix_review_status (status, priority),
    INDEX ix_review_run (run_id),
    INDEX ix_review_question (question_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 题目修订（不改写历史；Before/After/操作者/原因/时间）
CREATE TABLE qb_question_revision (
    id           BIGINT      NOT NULL PRIMARY KEY,
    question_id  BIGINT      NOT NULL,
    snapshot     JSON        NOT NULL COMMENT '修改后快照',
    before_snapshot JSON     NULL COMMENT '修改前快照（首次入库可为空）',
    reason       VARCHAR(500) NOT NULL,
    operator_id  BIGINT      NOT NULL,
    created_at   DATETIME(3) NOT NULL,
    INDEX ix_revision_question (question_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 后台审计（16.3：谁/何时/改了什么/为什么）
CREATE TABLE op_admin_audit_log (
    id          BIGINT       NOT NULL PRIMARY KEY,
    operator_id BIGINT       NOT NULL,
    action      VARCHAR(50)  NOT NULL,
    entity_type VARCHAR(50)  NOT NULL,
    entity_id   BIGINT       NOT NULL,
    before_data JSON         NULL,
    after_data  JSON         NULL,
    reason      VARCHAR(500) NULL,
    created_at  DATETIME(3)  NOT NULL,
    INDEX ix_audit_entity (entity_type, entity_id),
    INDEX ix_audit_operator (operator_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 用户反馈骨架（16.4；P2 仅建表）
CREATE TABLE op_feedback (
    id          BIGINT       NOT NULL PRIMARY KEY,
    user_id     BIGINT       NULL,
    question_id BIGINT       NULL,
    type        VARCHAR(30)  NOT NULL COMMENT 'QUESTION_ERROR/ANSWER_SUSPECT/FORMULA_RENDER/OTHER',
    content     VARCHAR(2000) NOT NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    created_at  DATETIME(3)  NOT NULL,
    updated_at  DATETIME(3)  NOT NULL,
    INDEX ix_feedback_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
