-- 出行轨迹分析与旅游智能服务平台数据库初始化脚本（MySQL 8.0）
-- 执行方式：mysql --default-character-set=utf8mb4 -uroot -p < backend/sql/init.sql
-- 文件本身为 UTF-8，SET NAMES 可避免 Windows 客户端默认 GBK 导致中文乱码
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS atom_traveler
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE atom_traveler;

CREATE TABLE IF NOT EXISTS sys_user (
  id BIGINT NOT NULL AUTO_INCREMENT,
  username VARCHAR(64) NOT NULL,
  password VARCHAR(100) NOT NULL,
  nickname VARCHAR(64) DEFAULT NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_role (
  id BIGINT NOT NULL AUTO_INCREMENT,
  code VARCHAR(32) NOT NULL,
  name VARCHAR(64) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_role_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_permission (
  id BIGINT NOT NULL AUTO_INCREMENT,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(64) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_permission_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_user_role (
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (user_id, role_id),
  CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE,
  CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES sys_role (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_role_permission (
  role_id BIGINT NOT NULL,
  permission_id BIGINT NOT NULL,
  PRIMARY KEY (role_id, permission_id),
  CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES sys_role (id) ON DELETE CASCADE,
  CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES sys_permission (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_config (
  config_key VARCHAR(64) NOT NULL,
  config_value VARCHAR(255) NOT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 角色
INSERT IGNORE INTO sys_role (id, code, name) VALUES
  (1, 'ADMIN', '管理员'),
  (2, 'USER', '普通用户');

-- 权限（RBAC 中的 permission）
INSERT IGNORE INTO sys_permission (id, code, name) VALUES
  (1, 'system:manage', '系统开关管理'),
  (2, 'user:manage', '用户与角色管理'),
  (3, 'route:plan', '路线规划'),
  (4, 'travel:ai', '旅游 AI 问答'),
  (5, 'spot:analyze', '景点 AI 分析'),
  (6, 'trajectory:analyze', '轨迹分析'),
  (7, 'path:complete', '轨迹补全');

-- ADMIN 拥有全部权限；USER 只能使用业务功能，不能管理系统开关和用户
INSERT IGNORE INTO sys_role_permission (role_id, permission_id) VALUES
  (1, 1), (1, 2), (1, 3), (1, 4), (1, 5), (1, 6), (1, 7),
  (2, 3), (2, 4), (2, 5), (2, 6), (2, 7);

-- 演示账号（BCrypt 加密）：
--   Step_miao / @Sst232617  -> ADMIN
--   user1     / 123456      -> USER
INSERT IGNORE INTO sys_user (id, username, password, nickname, enabled) VALUES
  (1, 'Step_miao', '$2a$10$fqkd21CxEmoMmOwtSvOt2.BOTYeg11SmVtsqOxjJBcq8JnT/PdHS.', '管理员', 1),
  (2, 'user1', '$2a$10$pTz8B9gPNJM8HGMm4k./VewsFYfeFR3osYf2WOcYf.MQdgzsJ9yTi', '演示用户', 1);

INSERT IGNORE INTO sys_user_role (user_id, role_id) VALUES
  (1, 1),
  (2, 2);

-- 系统开放状态初始值（运行时缓存在 Redis 的 atom:system:enabled）
INSERT IGNORE INTO sys_config (config_key, config_value) VALUES
  ('system.start_open', 'true');
