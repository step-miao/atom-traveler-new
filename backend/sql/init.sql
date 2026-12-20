-- 出行轨迹分析与旅游智能服务平台数据库初始化脚本（MySQL 8.0）
-- 执行方式：mysql --default-character-set=utf8mb4 -uroot -p < backend/sql/init.sql
-- 文件本身为 UTF-8，SET NAMES 可避免 Windows 客户端默认 GBK 导致中文乱码
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS atom_traveler
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE atom_traveler;

-- 账号表：学术模式授权是账号独立权益；token_version 用于密码重置/停用后立即作废旧 Token
CREATE TABLE IF NOT EXISTS users (
  id BIGINT NOT NULL AUTO_INCREMENT,
  username VARCHAR(64) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  academic_access TINYINT(1) NOT NULL DEFAULT 0,
  academic_access_expires_at DATETIME NULL,
  token_version INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  created_by BIGINT NULL,
  updated_by BIGINT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_users_username (username),
  KEY idx_users_status (status),
  KEY idx_users_academic (academic_access, academic_access_expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS roles (
  id BIGINT NOT NULL AUTO_INCREMENT,
  code VARCHAR(32) NOT NULL,
  name VARCHAR(64) NOT NULL,
  description VARCHAR(255) DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_roles_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS permissions (
  id BIGINT NOT NULL AUTO_INCREMENT,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(64) NOT NULL,
  category VARCHAR(64) DEFAULT NULL,
  description VARCHAR(255) DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_permissions_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_roles (
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (user_id, role_id),
  CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS role_permissions (
  role_id BIGINT NOT NULL,
  permission_id BIGINT NOT NULL,
  PRIMARY KEY (role_id, permission_id),
  CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE CASCADE,
  CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES permissions (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS admin_audit_logs (
  id BIGINT NOT NULL AUTO_INCREMENT,
  operator_user_id BIGINT NOT NULL,
  target_user_id BIGINT NULL,
  action VARCHAR(64) NOT NULL,
  result VARCHAR(16) NOT NULL DEFAULT 'SUCCESS',
  error_code VARCHAR(64) DEFAULT NULL,
  request_id VARCHAR(128) DEFAULT NULL,
  before_value TEXT NULL,
  after_value TEXT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_audit_target (target_user_id),
  KEY idx_audit_operator (operator_user_id),
  KEY idx_audit_action (action),
  KEY idx_audit_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_config (
  config_key VARCHAR(64) NOT NULL,
  config_value VARCHAR(255) NOT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 角色：只保留 ADMIN / USER，不创建“付费用户”角色
INSERT IGNORE INTO roles (id, code, name, description) VALUES
  (1, 'ADMIN', '管理员', '可使用两个模式并管理普通账号'),
  (2, 'USER', '普通用户', '默认可使用旅游模式，学术模式由独立授权决定');

-- 权限标识（与《RBAC权限与账号管理开发要求》一致）
INSERT IGNORE INTO permissions (id, code, name, category, description) VALUES
  (1, 'mode:tourism:access', '旅游模式访问', '模式访问', '进入旅游模式'),
  (2, 'mode:academic:access', '学术模式访问', '模式访问', '进入学术模式；普通用户还需 academic_access 有效且未过期'),
  (3, 'user:list', '查看账号列表', '账号管理', '查看账号列表'),
  (4, 'user:search', '按账号搜索', '账号管理', '按账号名搜索'),
  (5, 'user:create', '创建普通账号', '账号管理', '创建普通账号，初始状态 ACTIVE，默认仅旅游模式'),
  (6, 'user:academic-access:update', '修改学术模式授权', '账号管理', '开通或关闭普通账号的学术模式授权'),
  (7, 'user:status:update', '停用/启用账号', '账号管理', '停用或启用普通账号'),
  (8, 'user:password:reset', '重置账号密码', '账号管理', '重置普通账号密码并撤销会话'),
  (9, 'audit:read', '查看审计记录', '审计', '查看账号管理审计记录'),
  (10, 'system:manage', '系统开放状态与缓存运维', '系统管理', '开关系统开放状态、查看缓存统计和清理缓存');

-- 管理员拥有两个模式访问权限和全部管理权限；普通用户只有旅游模式静态权限
-- 普通用户的 mode:academic:access 由后端根据 academic_access 与 expires_at 动态计算
INSERT IGNORE INTO role_permissions (role_id, permission_id) VALUES
  (1, 1), (1, 2), (1, 3), (1, 4), (1, 5), (1, 6), (1, 7), (1, 8), (1, 9), (1, 10),
  (2, 1);

-- 演示账号（BCrypt 加密）；创建/修改者留空表示系统初始化
--   Step_miao / @Sst232617  -> ADMIN
--   user1     / 123456      -> USER（默认仅有旅游模式）
INSERT IGNORE INTO users (id, username, password_hash, status, academic_access, academic_access_expires_at, token_version, created_by, updated_by) VALUES
  (1, 'Step_miao', '$2a$10$fqkd21CxEmoMmOwtSvOt2.BOTYeg11SmVtsqOxjJBcq8JnT/PdHS.', 'ACTIVE', 0, NULL, 0, NULL, NULL),
  (2, 'user1', '$2a$10$pTz8B9gPNJM8HGMm4k./VewsFYfeFR3osYf2WOcYf.MQdgzsJ9yTi', 'ACTIVE', 0, NULL, 0, NULL, NULL);

INSERT IGNORE INTO user_roles (user_id, role_id) VALUES
  (1, 1),
  (2, 2);

-- 系统开放状态初始值（运行时缓存在 Redis 的 atom:system:enabled）
INSERT IGNORE INTO sys_config (config_key, config_value) VALUES
  ('system.start_open', 'true');
