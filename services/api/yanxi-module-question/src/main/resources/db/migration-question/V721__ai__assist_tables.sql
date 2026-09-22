-- P8 AI 辅助域（用户指令 §八：AI 草稿永不覆盖人工解析；candidate 语义永不直接 Verified）
-- 学习解释不落库（即时性 + 上下文含用户作答，不留存隐私面）；解析草稿独立表，审核后人工采纳

CREATE TABLE ai_explanation_draft (
    id           BIGINT      NOT NULL PRIMARY KEY,
    question_id  BIGINT      NOT NULL,
    purpose      VARCHAR(64) NOT NULL DEFAULT 'EXPLANATION_DRAFT',
    content      TEXT        NOT NULL COMMENT 'AI 草稿（结构化 JSON：draft 文本等）',
    provider     VARCHAR(32) NOT NULL,
    model        VARCHAR(64) NOT NULL,
    is_mock      TINYINT(1)  NOT NULL DEFAULT 0 COMMENT 'Mock 生成标记——不得冒充真实 AI 草稿',
    prompt_version INT       NOT NULL DEFAULT 1,
    status       VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/ADOPTED/DISCARDED',
    adopted_by   BIGINT      NULL COMMENT '人工采纳者（审核流：采纳后进入题目需走 revision）',
    created_by   BIGINT      NULL,
    created_at   DATETIME(3) NOT NULL,
    updated_at   DATETIME(3) NOT NULL,
    INDEX ix_draft_question (question_id, status),
    INDEX ix_draft_status (status, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '解析草稿（AI 辅助起草——人工审核后才可发布）';
