-- P6：运营配置表（计划书 48.P6 风险条目：复习每日期上限 + 溢出顺延策略写入 op_config）
-- 通用 KV：P14 运营后台接管编辑；应用侧只读，缺省值兜底
CREATE TABLE op_config (
    cfg_key     VARCHAR(64)  NOT NULL PRIMARY KEY,
    cfg_value   VARCHAR(255) NOT NULL,
    description VARCHAR(255) NULL,
    updated_at  DATETIME(3)  NOT NULL,
    updated_by  BIGINT       NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

INSERT INTO op_config (cfg_key, cfg_value, description, updated_at) VALUES
    ('wrongbook.review_daily_limit', '50', '每日「今日待复习」出队上限；超出部分自然顺延（next_review_at 不变，次日继续到期）', NOW(3)),
    ('wrongbook.default_question_count', '15', '薄弱点短训默认题数（17.J）', NOW(3));
