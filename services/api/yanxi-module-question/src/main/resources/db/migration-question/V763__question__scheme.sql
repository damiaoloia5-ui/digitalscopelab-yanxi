-- ============================================================
-- V763 · question 模块：题目科目归属（数一/数二/数三/408 卷隔离）
-- scheme_id 直挂 tax_exam_scheme；历史数据按 试卷→方案 回填。
-- 训练生成按卷隔离：快速开始/随机训练以本列为主、试卷推导为辅（双通道）。
-- ============================================================

ALTER TABLE qb_question
    ADD COLUMN scheme_id BIGINT NULL COMMENT '科目方案（数一/数二/数三/408；真题归属卷）' AFTER question_type_id,
    ADD INDEX ix_qb_question_scheme (scheme_id);

-- 回填：已挂卷的历史题按 试卷方案 归属
UPDATE qb_question q
JOIN qb_paper_question pq ON pq.question_id = q.id
JOIN qb_paper p ON p.id = pq.paper_id
SET q.scheme_id = p.scheme_id
WHERE q.scheme_id IS NULL;
