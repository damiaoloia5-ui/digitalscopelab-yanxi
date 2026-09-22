-- P8：prompt_template 种子（§二十四：接 API 前 Prompt 就绪；DRAFT 状态，D1-LIVE 评测过门槛后置 ACTIVE）
-- 注：ai.flag.* 种子在 practice/V702（op_config 同目录——ingest-only 测试无该表）
-- 模板与 app/prompts.py PURPOSE_PROMPTS 内置版一致（DB 优先、内置兜底——双源同构）
INSERT INTO prompt_template (id, purpose, version, template, variables, eval_score, status, created_at) VALUES
  (72001, 'ANNOTATE_KP', 1, '你是考研题库的知识点标注助手。为下列题目建议 1-3 个知识点。\n知识树候选（仅可从中选择）：{{kpCandidates}}\n题目：{{stem}}\n选项：{{options}}\n要求：只输出 JSON；kpNames 必须来自候选列表；置信度 0-1；结果仅作为候选，等待人工确认。',
   '["kpCandidates","stem","options"]', NULL, 'DRAFT', NOW(3)),
  (72002, 'ANNOTATE_PATTERN', 1, '你是考研题库的考法标注助手。为下列题目建议 1-2 个考法。\n考法库候选（仅可从中选择）：{{patternCandidates}}\n题目：{{stem}}\n要求：只输出 JSON；patternNames 必须来自候选列表；结果仅作为候选，等待人工确认。',
   '["patternCandidates","stem"]', NULL, 'DRAFT', NOW(3)),
  (72003, 'LEARN_EXPLAIN', 1, '你是考研数学/408 的辅导老师。学生请求讲解（{{kind}}）。\n题目：{{stem}}\n正确答案：{{answer}}\n解析：{{explanation}}\n学生作答：{{userAnswer}}\n要求：只输出 JSON；讲解不超过 300 字；keySteps 按步骤列出；不得编造题目中不存在的信息。',
   '["kind","stem","answer","explanation","userAnswer"]', NULL, 'DRAFT', NOW(3)),
  (72004, 'WRONG_REASON_SUGGEST', 1, '根据学生的错误模式建议错因标签（概念错误/计算错误/审题错误/记忆错误/方法错误/步骤遗漏/粗心/时间不足）。\n题目：{{stem}}\n学生答案：{{userAnswer}}\n正确答案：{{answer}}\n耗时：{{timeSpentMs}}ms\n只输出 JSON。',
   '["stem","userAnswer","answer","timeSpentMs"]', NULL, 'DRAFT', NOW(3)),
  (72005, 'EXPLANATION_DRAFT', 1, '为下列考研真题起草解析（人工审核后才可发布；标记 AI 辅助）。\n题目：{{stem}}\n正确答案：{{answer}}\n知识点：{{kpNames}}\n要求：只输出 JSON；draft 含分步过程与考点总结；不超过 500 字。',
   '["stem","answer","kpNames"]', NULL, 'DRAFT', NOW(3)),
  (72006, 'VARIANT_GENERATE', 1, '基于母题生成一道同考点变式题（更换数值与情境，题意明确、答案自洽）。\n母题：{{stem}}\n答案：{{answer}}\n考点：{{kpNames}}\n要求：只输出 JSON；options 为 4 个选项（key/text）。',
   '["stem","answer","kpNames"]', NULL, 'DRAFT', NOW(3));
