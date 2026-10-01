-- ============================================================
-- V764 · user 模块：备考科目（选科）
-- target_scheme_ids：tax_exam_scheme.id 数组（JSON）。
-- 用户可多选（如 数学二 + 408 + 英语一）；为空 = 未选科，
-- 双端按"全部科目 + 第一项默认"回退。科目体系纯数据驱动，
-- 未来新增考试/方案无需改表。
-- ============================================================

ALTER TABLE sys_user
    ADD COLUMN target_scheme_ids JSON NULL COMMENT '备考科目（tax_exam_scheme.id 数组）' AFTER avatar_object_key;
