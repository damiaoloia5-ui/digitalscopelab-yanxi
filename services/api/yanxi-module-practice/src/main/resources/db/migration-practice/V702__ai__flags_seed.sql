-- P8：AI Feature Flags 种子（用户指令 §二十三：默认全部关闭；与 op_config 同目录）
INSERT INTO op_config (cfg_key, cfg_value, description, updated_at) VALUES
  ('ai.flag.AI_ENABLED', '0', 'AI 总闸（默认关；开启需真实 Provider 已配置）', NOW(3)),
  ('ai.flag.AI_EXPLANATION_ENABLED', '0', '学习解释/错因建议', NOW(3)),
  ('ai.flag.AI_TAGGING_ENABLED', '0', '知识点/考法 AI 初标 + 解析起草（内容生产侧）', NOW(3)),
  ('ai.flag.AI_VARIANT_ENABLED', '0', '变式题生成（默认关，48.P8）', NOW(3)),
  ('ai.flag.AI_GRADING_ENABLED', '0', '主观题 AI 批改（P9 接入）', NOW(3)),
  ('ai.flag.VECTOR_SEARCH_ENABLED', '0', '向量召回（D3 后接 Qdrant/真实 Embedding）', NOW(3));
