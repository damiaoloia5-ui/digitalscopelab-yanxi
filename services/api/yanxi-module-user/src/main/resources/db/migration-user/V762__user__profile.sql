-- ============================================================
-- V762 · user 模块：个人中心（头像）
-- avatar_object_key：MinIO 对象键（服务端生成，avatar/u/{userId}/{sha256}.{ext}）
-- 下载走短时签名 URL（不落公网明链）。
-- ============================================================

ALTER TABLE sys_user
    ADD COLUMN avatar_object_key VARCHAR(255) NULL COMMENT '头像对象键（MinIO）' AFTER nickname;
