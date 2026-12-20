MERGE INTO roles (id, code, name, description) KEY (id) VALUES
  (1, 'ADMIN', '管理员', '可使用两个模式并管理普通账号'),
  (2, 'USER', '普通用户', '默认可使用旅游模式，学术模式由独立授权决定');

MERGE INTO permissions (id, code, name, category, description) KEY (id) VALUES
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

MERGE INTO role_permissions (role_id, permission_id) KEY (role_id, permission_id) VALUES
  (1, 1), (1, 2), (1, 3), (1, 4), (1, 5), (1, 6), (1, 7), (1, 8), (1, 9), (1, 10),
  (2, 1);

MERGE INTO users (id, username, password_hash, status, academic_access, academic_access_expires_at, token_version, created_by, updated_by) KEY (id) VALUES
  (1, 'Step_miao', '$2a$10$fqkd21CxEmoMmOwtSvOt2.BOTYeg11SmVtsqOxjJBcq8JnT/PdHS.', 'ACTIVE', 0, NULL, 0, NULL, NULL),
  (2, 'user1', '$2a$10$pTz8B9gPNJM8HGMm4k./VewsFYfeFR3osYf2WOcYf.MQdgzsJ9yTi', 'ACTIVE', 0, NULL, 0, NULL, NULL);

MERGE INTO user_roles (user_id, role_id) KEY (user_id, role_id) VALUES
  (1, 1),
  (2, 2);

MERGE INTO sys_config (config_key, config_value) KEY (config_key) VALUES
  ('system.start_open', 'true');
