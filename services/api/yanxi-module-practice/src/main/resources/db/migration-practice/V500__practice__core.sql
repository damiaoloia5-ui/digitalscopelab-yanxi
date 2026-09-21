-- P3 训练域（计划书 17/19/35 章；用户指令 §5-7：Session/Instance/AnswerEvent/Snapshot/洗牌映射）
-- 题目是静态资产，训练记录是用户行为 —— 与 qb_ 严格分离（pr_/gr_ 前缀）。

CREATE TABLE pr_session (
    id                 BIGINT       NOT NULL PRIMARY KEY,
    uuid               CHAR(36)     NOT NULL,
    user_id            BIGINT       NOT NULL,
    mode               VARCHAR(30)  NOT NULL COMMENT 'PAPER(原卷)/SPECIAL(专项)/CUSTOM(自定义)/RANDOM(P5预留)',
    paper_id           BIGINT       NULL COMMENT '原卷模式必填',
    config_snapshot    JSON         NOT NULL COMMENT '筛选器/时长/洗牌开关等配置快照',
    question_ids       JSON         NOT NULL COMMENT '有序题目清单（display_order 序）',
    status             VARCHAR(20)  NOT NULL DEFAULT 'CREATED' COMMENT 'CREATED/RUNNING/PAUSED/SUBMITTED/FINISHED/ABANDONED',
    total_score        DECIMAL(6,1) NULL COMMENT '交卷后总分',
    duration_seconds   INT          NULL COMMENT '实际用时',
    deadline_at        DATETIME(3)  NULL COMMENT '限时模式服务端权威截止',
    paused_at          DATETIME(3)  NULL,
    remaining_seconds  INT          NULL COMMENT '暂停时剩余秒数',
    client_session_key CHAR(64)     NULL COMMENT '幂等/离线创建冲突识别',
    started_at         DATETIME(3)  NULL,
    submitted_at       DATETIME(3)  NULL,
    created_at         DATETIME(3)  NOT NULL,
    updated_at         DATETIME(3)  NOT NULL,
    CONSTRAINT uq_session_uuid UNIQUE (uuid),
    CONSTRAINT uq_session_client_key UNIQUE (client_session_key),
    INDEX ix_session_user_status (user_id, status),
    INDEX ix_session_user_started (user_id, started_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Question Instance：训练中的题目实例（快照版本 + 洗牌映射 + 得分权重）
CREATE TABLE pr_question_instance (
    id              BIGINT       NOT NULL PRIMARY KEY,
    session_id      BIGINT       NOT NULL,
    question_id     BIGINT       NOT NULL COMMENT '静态资产引用',
    display_order   INT          NOT NULL,
    snapshot        JSON         NOT NULL COMMENT '作答时题目完整快照（blocks/options/answer/score），历史训练永远看到当时版本',
    snapshot_version INT         NOT NULL DEFAULT 1,
    option_permutation JSON      NULL COMMENT '洗牌映射 {display:[C,A,D,B]}，仅存映射不复制题（19.3 红线）',
    score_weight    DECIMAL(5,1) NOT NULL DEFAULT 1.0,
    status          VARCHAR(20)  NOT NULL DEFAULT 'NOT_VISITED' COMMENT 'NOT_VISITED/ANSWERED/FLAGGED/UNANSWERED',
    answered_at     DATETIME(3)  NULL,
    created_at      DATETIME(3)  NOT NULL,
    updated_at      DATETIME(3)  NOT NULL,
    CONSTRAINT uq_instance_session_order UNIQUE (session_id, display_order),
    INDEX ix_instance_session_q (session_id, question_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Answer Event：作答事件（未来画像/薄弱分析/AI 推荐的数据地基；多事件保留修改轨迹）
CREATE TABLE pr_answer_event (
    id                BIGINT       NOT NULL PRIMARY KEY,
    instance_id       BIGINT       NOT NULL,
    user_id           BIGINT       NOT NULL,
    user_answer       JSON         NOT NULL COMMENT '用户提交（选择题为 display 位置的原始 key）',
    is_final          TINYINT      NOT NULL DEFAULT 0 COMMENT '每题最后一次提交=1',
    edit_count        INT          NOT NULL DEFAULT 0 COMMENT '修改次数（第 n 次提交 n-1）',
    started_at        DATETIME(3)  NULL COMMENT '本题开始查看时间',
    dwell_ms          INT          NULL COMMENT '停留时长',
    hint_used         TINYINT      NOT NULL DEFAULT 0,
    revealed          TINYINT      NOT NULL DEFAULT 0 COMMENT '是否查看解析/答案',
    client_op_id      CHAR(64)     NULL COMMENT '同步幂等键',
    created_at        DATETIME(3)  NOT NULL,
    INDEX ix_answer_instance (instance_id),
    CONSTRAINT uq_answer_client_op UNIQUE (client_op_id),
    INDEX ix_answer_user (user_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 判分结果（规则评分；P9 预留 AI/人工字段）
CREATE TABLE gr_attempt (
    id              BIGINT       NOT NULL PRIMARY KEY,
    uuid            CHAR(36)     NOT NULL,
    user_id         BIGINT       NOT NULL,
    question_id     BIGINT       NOT NULL,
    session_id      BIGINT       NOT NULL,
    instance_id     BIGINT       NOT NULL,
    answer          JSON         NOT NULL COMMENT '映射回原始 key 后的用户答案',
    result          VARCHAR(20)  NOT NULL COMMENT 'CORRECT/WRONG/PARTIAL/PENDING/UNGRADED',
    score_awarded   DECIMAL(5,1) NOT NULL DEFAULT 0,
    max_score       DECIMAL(5,1) NOT NULL DEFAULT 0,
    time_spent_ms   INT          NULL,
    hint_used_count INT          NOT NULL DEFAULT 0,
    graded_by       VARCHAR(20)  NOT NULL DEFAULT 'RULE' COMMENT 'RULE/ALIAS/AI/HUMAN（P9 预留）',
    ai_confidence   DECIMAL(5,4) NULL,
    detail          JSON         NULL COMMENT '判定过程（对错明细/评分点反馈，P9 扩展）',
    manual_score    DECIMAL(5,1) NULL COMMENT 'P9 人工评分预留',
    created_at      DATETIME(3)  NOT NULL,
    CONSTRAINT uq_attempt_uuid UNIQUE (uuid),
    CONSTRAINT uq_attempt_session_instance UNIQUE (session_id, instance_id),
    INDEX ix_attempt_user_q (user_id, question_id, created_at),
    INDEX ix_attempt_user (user_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
