-- P10 学习画像 v2（计划书 21.2/48.P10）：掌握度参数集中配置（后台可调、校准后覆盖默认）

CREATE TABLE pf_mastery_config (
    cfg_key    VARCHAR(64)  NOT NULL PRIMARY KEY,
    cfg_value  VARCHAR(100) NOT NULL,
    note       VARCHAR(255) NULL,
    updated_at DATETIME(3)  NOT NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '掌握度 v2 参数（21.2 权重与衰减；P10 校准用真实数据相关性验证后调整）';

INSERT INTO pf_mastery_config (cfg_key, cfg_value, note, updated_at) VALUES
  ('w_recent', '0.45', '近 90 天衰减正确率权重', NOW(3)),
  ('w_long', '0.20', '全历史平滑正确率权重', NOW(3)),
  ('w_speed', '0.15', '速度因子权重（期望/实际，cap 1.15）', NOW(3)),
  ('w_hint', '0.15', '提示惩罚权重（提示做对 0.5 次对）', NOW(3)),
  ('w_retention', '0.05', '复习保持率权重', NOW(3)),
  ('recent_window_days', '90', '近期窗口（天）', NOW(3)),
  ('recent_half_life_days', '30', '近期半衰期（天）', NOW(3)),
  ('consec_floor', '0.5', '连续错误惩罚下限', NOW(3)),
  ('consec_step', '0.15', '每次连续错追加惩罚', NOW(3)),
  ('decay_tau_days', '45', '记忆衰减 τ（天）', NOW(3)),
  ('decay_floor', '0.3', '记忆衰减下限', NOW(3));
