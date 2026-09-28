-- P13 离线与跨端同步（计划书 38 章）：变更日志（服务端权威 + 客户端事件上推）
CREATE TABLE sync_changelog (
    id         BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '全局 seq（pull 游标）',
    user_id    BIGINT       NOT NULL,
    entity     VARCHAR(40)  NOT NULL COMMENT 'ATTEMPT/SESSION_STATE/FAVORITE/WB_ENTRY/PROFILE/QUESTION_REVISION',
    entity_id  VARCHAR(64)  NOT NULL,
    op         VARCHAR(16)  NOT NULL COMMENT 'UPSERT/APPEND/DELETE',
    payload    JSON         NOT NULL,
    device_id  VARCHAR(64)  NULL,
    created_at DATETIME(3)  NOT NULL,
    INDEX ix_sync_user_seq (user_id, id),
    INDEX ix_sync_entity (entity, entity_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '变更日志（38.2 下行 pull 数据源；派生数据只由服务端从事件流计算）';

-- 客户端操作幂等账本（client_op_id 去重——同一操作重复上推不产生重复记录）
CREATE TABLE sync_client_op (
    client_op_id     VARCHAR(64) NOT NULL PRIMARY KEY,
    user_id          BIGINT      NOT NULL,
    device_id        VARCHAR(64) NOT NULL,
    entity           VARCHAR(40) NOT NULL,
    entity_id        VARCHAR(64) NOT NULL,
    accepted         TINYINT(1)  NOT NULL DEFAULT 1,
    conflict_reason  VARCHAR(200) NULL,
    applied_at       DATETIME(3) NOT NULL,
    INDEX ix_op_user (user_id, applied_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '上行幂等账本（38.1：client_op_id UUID 去重）';

-- 离线题包（下载/校验/管理）
CREATE TABLE sync_offline_pack (
    id           BIGINT       NOT NULL PRIMARY KEY,
    scheme_id    BIGINT       NULL,
    scope        VARCHAR(200) NOT NULL COMMENT '范围描述（如 数二全部/408-数据结构）',
    question_ids JSON         NOT NULL,
    content_sha  CHAR(64)     NOT NULL COMMENT '内容 sha256（客户端防篡改校验）',
    version      INT          NOT NULL DEFAULT 1,
    status       VARCHAR(20)  NOT NULL DEFAULT 'READY' COMMENT 'BUILDING/READY/RETIRED',
    built_at     DATETIME(3)  NOT NULL,
    INDEX ix_pack_status (status, built_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '离线题包清单（38 章：下载校验防篡改）';
