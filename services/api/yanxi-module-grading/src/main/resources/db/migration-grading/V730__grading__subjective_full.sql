-- P9 主观题与填空完整批改（计划书 22 章 / 35 章）
-- 评分域表族：qb_answer_alias（L2 别名）/ qb_scoring_rubric（评分点）/ gr_subjective_review（复核队列）/
-- gr_score_revision（改判版本链）/ qb_question_hint（分层提示）

CREATE TABLE qb_answer_alias (
    id              BIGINT       NOT NULL PRIMARY KEY,
    question_id     BIGINT       NOT NULL,
    sub_question_id BIGINT       NULL,
    blank_index     INT          NOT NULL DEFAULT 0 COMMENT '第几空（0=单空题）',
    alias           VARCHAR(500) NOT NULL COMMENT '别名原文（人工维护 + AI 建议候选）',
    normalized_form VARCHAR(500) NOT NULL COMMENT 'L1 规范化形式（命中索引）',
    source          VARCHAR(16)  NOT NULL DEFAULT 'HUMAN' COMMENT 'HUMAN/AI_CACHE（L3 判定回填需人工确认后转 HUMAN）',
    verified        TINYINT(1)   NOT NULL DEFAULT 0,
    created_at      DATETIME(3)  NOT NULL,
    INDEX ix_alias_question_blank (question_id, sub_question_id, blank_index),
    INDEX ix_alias_normalized (question_id, normalized_form)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '填空 L2 别名表（22.7：持续回填让 L3 命中率下降）';

CREATE TABLE qb_scoring_rubric (
    id              BIGINT       NOT NULL PRIMARY KEY,
    question_id     BIGINT       NOT NULL,
    sub_question_id BIGINT       NULL,
    item_order      INT          NOT NULL COMMENT '步骤序（与分步作答对齐）',
    description     VARCHAR(1000) NOT NULL COMMENT '评分点描述',
    score           DECIMAL(5,2) NOT NULL COMMENT '该评分点分值（Σ=题满分，录入校验）',
    kp_node_id      BIGINT       NULL,
    expected_keywords JSON       NULL COMMENT '命中关键词（人工/AI 参考）',
    critical        TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '关键步骤（缺失则总分校准，22.2）',
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/RETIRED',
    created_by      BIGINT       NULL,
    created_at      DATETIME(3)  NOT NULL,
    updated_at      DATETIME(3)  NOT NULL,
    INDEX ix_rubric_question (question_id, sub_question_id, item_order)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT 'Rubric 评分点（Σscore=题满分校验；22.3 红线：无 rubric 不进 AI 批改）';

CREATE TABLE gr_subjective_review (
    id             BIGINT       NOT NULL PRIMARY KEY,
    attempt_id     BIGINT       NOT NULL COMMENT 'gr_attempt.id',
    question_id    BIGINT       NOT NULL,
    user_id        BIGINT       NOT NULL,
    reason         VARCHAR(50)  NOT NULL COMMENT 'LOW_CONFIDENCE/CONTRADICTION/APPEAL',
    ai_confidence  DECIMAL(5,4) NULL,
    ai_payload     JSON         NULL COMMENT 'AI 原始输出（复核证据）',
    ai_total       DECIMAL(5,2) NULL COMMENT 'AI 区间估计（低置信不直接出分）',
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RESOLVED',
    resolved_total DECIMAL(5,2) NULL,
    resolved_by    BIGINT       NULL,
    resolved_at    DATETIME(3)  NULL,
    created_at     DATETIME(3)  NOT NULL,
    INDEX ix_review_status (status, created_at),
    INDEX ix_review_attempt (attempt_id),
    CONSTRAINT uq_review_attempt UNIQUE (attempt_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '主观题人工复核队列（22.5 低置信 / 22.6 申诉）';

CREATE TABLE gr_score_revision (
    id          BIGINT      NOT NULL PRIMARY KEY,
    attempt_id  BIGINT      NOT NULL,
    before_total DECIMAL(5,2) NOT NULL,
    after_total DECIMAL(5,2) NOT NULL,
    review_id   BIGINT      NULL COMMENT '关联复核记录',
    reason      VARCHAR(500) NOT NULL,
    operator_id BIGINT      NOT NULL,
    created_at  DATETIME(3) NOT NULL,
    INDEX ix_revision_attempt (attempt_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '改判版本链（22.6：改判写版本并回退/补分）';

CREATE TABLE qb_question_hint (
    id             BIGINT      NOT NULL PRIMARY KEY,
    question_id    BIGINT      NOT NULL,
    level          INT         NOT NULL COMMENT '1 考点 / 2 总体思路 / 3 关键公式步骤 / 4 部分解法（22.8）',
    content_blocks JSON        NOT NULL,
    created_at     DATETIME(3) NOT NULL,
    updated_at     DATETIME(3) NOT NULL,
    CONSTRAINT uq_hint_question_level UNIQUE (question_id, level)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '分层提示（完整解析独立于提示；使用计数在 attempt 侧）';

-- gr_attempt 已有 hint_used_count（V500）；本阶段补拍照作答两列
ALTER TABLE gr_attempt
    ADD COLUMN answer_image_key VARCHAR(500) NULL COMMENT '拍照作答原图（OCR 转写确认后存文本）',
    ADD COLUMN transcription_confirmed TINYINT(1) NOT NULL DEFAULT 1 COMMENT '拍照流：用户已确认转写文本';
