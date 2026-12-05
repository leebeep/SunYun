-- ============================================================
-- 隼云ERP (SunYun) SaaS 平台管理库 sy_platform 初始化脚本
-- ============================================================
CREATE DATABASE IF NOT EXISTS `sy_platform` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `sy_platform`;

-- 1. 租户主表
CREATE TABLE IF NOT EXISTS `sys_tenant` (
  `tenant_id`      BIGINT       NOT NULL AUTO_INCREMENT COMMENT '租户ID',
  `tenant_code`    VARCHAR(32)  NOT NULL COMMENT '租户简码（3~16位小写字母/数字，如 hntf）',
  `credit_code`    VARCHAR(32)  NOT NULL COMMENT '18位统一社会信用代码（法定唯一标识）',
  `tenant_name`    VARCHAR(128) NOT NULL COMMENT '企业名称',
  `enterp_cd`      VARCHAR(32)  DEFAULT '' COMMENT '10位海关企业编码',
  `biz_db_name`    VARCHAR(64)  NOT NULL COMMENT '业务库名 sy_tenant_<tenant_code>',
  `mirror_db_name` VARCHAR(64)  NOT NULL COMMENT '海关镜像库名 sy_mirror_<tenant_code>',
  `status`         CHAR(1)      NOT NULL DEFAULT '0' COMMENT '状态（0正常 1停用）',
  `expire_time`    DATETIME     DEFAULT NULL COMMENT '到期时间（NULL表示永久）',
  `max_users`      INT          NOT NULL DEFAULT 0 COMMENT '最大用户数配额（0不限制）',
  `contact_name`   VARCHAR(64)  DEFAULT '' COMMENT '联系人',
  `contact_phone`  VARCHAR(32)  DEFAULT '' COMMENT '联系电话',
  `create_by`      VARCHAR(64)  DEFAULT '' COMMENT '创建者',
  `create_time`    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`      VARCHAR(64)  DEFAULT '' COMMENT '更新者',
  `update_time`    DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `remark`         VARCHAR(500) DEFAULT '' COMMENT '备注',
  PRIMARY KEY (`tenant_id`),
  UNIQUE KEY `uk_tenant_code` (`tenant_code`),
  UNIQUE KEY `uk_credit_code` (`credit_code`),
  UNIQUE KEY `uk_biz_db_name` (`biz_db_name`),
  UNIQUE KEY `uk_mirror_db_name` (`mirror_db_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='SaaS租户主表';

-- 2. 租户海关客户端接入配置表
CREATE TABLE IF NOT EXISTS `sys_tenant_customs_client` (
  `id`                     BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tenant_id`              BIGINT       NOT NULL COMMENT '租户ID',
  `tenant_code`            VARCHAR(32)  NOT NULL COMMENT '租户简码',
  `mirror_db_name`         VARCHAR(64)  NOT NULL COMMENT '镜像库名 sy_mirror_<tenant_code>',
  `mirror_db_user`         VARCHAR(64)  NOT NULL COMMENT '镜像库最小权限账号 ct_<tenant_code>',
  `mirror_db_password_enc` VARCHAR(512) NOT NULL COMMENT '镜像库密码（AES-256密文）',
  `tunnel_user`            VARCHAR(64)  NOT NULL COMMENT 'SSH隧道Linux账号 ct_<tenant_code>',
  `tunnel_host`            VARCHAR(128) DEFAULT '' COMMENT '隧道网关地址',
  `tunnel_port`            INT          DEFAULT 22 COMMENT '隧道SSH端口',
  `ssh_key_fingerprint`    VARCHAR(128) DEFAULT '' COMMENT 'ed25519公钥指纹',
  `tunnel_status`          CHAR(1)      NOT NULL DEFAULT '0' COMMENT '隧道状态（0未签发 1已启用 2已吊销）',
  `last_issued_time`       DATETIME     DEFAULT NULL COMMENT '最近签发隧道包时间',
  `last_heartbeat_time`    DATETIME     DEFAULT NULL COMMENT '最近客户端回执/采集时间',
  `create_time`            DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`            DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `remark`                 VARCHAR(500) DEFAULT '' COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_client_tenant_id` (`tenant_id`),
  UNIQUE KEY `uk_client_tenant_code` (`tenant_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='租户海关客户端接入配置表';

-- 3. 平台超级管理员表（与租户内 sys_user 完全隔离）
CREATE TABLE IF NOT EXISTS `sys_platform_user` (
  `user_id`     BIGINT       NOT NULL AUTO_INCREMENT COMMENT '平台用户ID',
  `user_name`   VARCHAR(64)  NOT NULL COMMENT '登录账号',
  `nick_name`   VARCHAR(64)  NOT NULL COMMENT '显示名称',
  `password`    VARCHAR(128) NOT NULL COMMENT 'BCrypt加密密码',
  `status`      CHAR(1)      NOT NULL DEFAULT '0' COMMENT '状态（0正常 1停用）',
  `create_time` DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `remark`      VARCHAR(255) DEFAULT '' COMMENT '备注',
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `uk_platform_user_name` (`user_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='SaaS平台超级管理员表';

-- 4. 平台敏感操作审计日志表
CREATE TABLE IF NOT EXISTS `sys_platform_oper_log` (
  `log_id`      BIGINT        NOT NULL AUTO_INCREMENT COMMENT '日志ID',
  `operator`    VARCHAR(64)   NOT NULL COMMENT '操作人',
  `tenant_code` VARCHAR(32)   DEFAULT '' COMMENT '目标租户简码',
  `action`      VARCHAR(64)   NOT NULL COMMENT '动作（CREATE_TENANT/TOGGLE_STATUS/RESET_MIRROR_PWD等）',
  `detail`      VARCHAR(1000) DEFAULT '' COMMENT '操作详情（脱敏）',
  `ipaddr`      VARCHAR(64)   DEFAULT '' COMMENT '操作IP',
  `status`      CHAR(1)       DEFAULT '0' COMMENT '结果（0成功 1失败）',
  `error_msg`   VARCHAR(500)  DEFAULT '' COMMENT '错误信息',
  `create_time` DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (`log_id`),
  KEY `idx_platform_log_tenant` (`tenant_code`),
  KEY `idx_platform_log_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='SaaS平台敏感操作审计日志表';

-- 初始化默认平台超级管理员：账号 platform_admin，默认密码 admin123（生产环境请立即修改）
INSERT IGNORE INTO `sys_platform_user` (`user_id`, `user_name`, `nick_name`, `password`, `status`, `remark`)
VALUES (1, 'platform_admin', '平台超级管理员', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '默认平台超管');

-- 5. 平台参数配置表（键值，如隧道网关平台默认地址）
CREATE TABLE IF NOT EXISTS `sys_platform_config` (
  `config_key`   VARCHAR(64)  NOT NULL COMMENT '参数键',
  `config_value` VARCHAR(500) DEFAULT '' COMMENT '参数值',
  `remark`       VARCHAR(255) DEFAULT '' COMMENT '说明',
  `update_by`    VARCHAR(64)  DEFAULT '' COMMENT '更新者',
  `update_time`  DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='SaaS平台参数配置表';

INSERT IGNORE INTO `sys_platform_config` (`config_key`, `config_value`, `remark`)
VALUES ('platform.tunnel.host', '', '隧道网关平台默认地址（域名或IP，可带端口），生成隧道包时兜底');
