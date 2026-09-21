-- P5 随机训练 + 反记忆 + 智能组卷（计划书 35 章 tax_paper_blueprint/sys_user_preference + 指令 §26 训练预设）

-- 考试蓝图（配置驱动组卷结构；方案版本级，禁止代码硬编码"408 有 40 道选择题"）
CREATE TABLE tax_exam_blueprint (
    id               BIGINT       NOT NULL PRIMARY KEY,
    scheme_version_id BIGINT      NOT NULL,
    name             VARCHAR(191) NOT NULL,
    blueprint        JSON         NOT NULL COMMENT 'sections[{code,questionType,count,scoreEach,disciplineRatio{nodeId:ratio}}]/totalScore/durationMinutes',
    status           VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DEPRECATED',
    created_at       DATETIME(3)  NOT NULL,
    updated_at       DATETIME(3)  NOT NULL,
    INDEX ix_blueprint_version (scheme_version_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 训练预设（保存配置快照——不保存题目 ID，每次启动重新选择）
CREATE TABLE pr_training_preset (
    id           BIGINT       NOT NULL PRIMARY KEY,
    user_id      BIGINT       NOT NULL,
    name         VARCHAR(100) NOT NULL,
    config       JSON         NOT NULL COMMENT 'PracticeFilter + strategy + antiMemory 等完整配置',
    created_at   DATETIME(3)  NOT NULL,
    updated_at   DATETIME(3)  NOT NULL,
    INDEX ix_preset_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 用户偏好（默认洗牌开关/即时反馈等）
CREATE TABLE sys_user_preference (
    user_id     BIGINT       NOT NULL PRIMARY KEY,
    config      JSON         NOT NULL,
    updated_at  DATETIME(3)  NOT NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
