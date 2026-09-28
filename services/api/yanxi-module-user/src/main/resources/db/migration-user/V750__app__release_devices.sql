-- P11 桌面端（48.P11）：应用发布版本 + 登录设备管理
CREATE TABLE op_app_release (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    platform    VARCHAR(16)  NOT NULL COMMENT 'WIN/ANDROID',
    version     VARCHAR(32)  NOT NULL,
    channel     VARCHAR(16)  NOT NULL DEFAULT 'stable' COMMENT 'stable/beta',
    notes       VARCHAR(2000) NULL,
    mandatory   TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '强制更新（低于该版本必须升级）',
    download_url VARCHAR(1000) NULL,
    published_at DATETIME(3) NULL,
    created_at  DATETIME(3)  NOT NULL,
    CONSTRAINT uq_release UNIQUE (platform, channel, version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '客户端发布记录（更新检查数据源）';

CREATE TABLE sys_user_device (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    device_uuid VARCHAR(64) NOT NULL,
    platform    VARCHAR(16) NOT NULL DEFAULT 'WIN',
    device_name VARCHAR(120) NULL,
    last_seen_at DATETIME(3) NOT NULL,
    created_at  DATETIME(3) NOT NULL,
    revoked_at  DATETIME(3) NULL COMMENT '登出设备（下线）',
    CONSTRAINT uq_device UNIQUE (user_id, device_uuid),
    INDEX ix_device_user (user_id, last_seen_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '登录设备管理（48.P11 设备注册）';
