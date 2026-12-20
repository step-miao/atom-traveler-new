MERGE INTO sys_role (id, code, name) KEY (id) VALUES
  (1, 'ADMIN', '管理员'),
  (2, 'USER', '普通用户');

MERGE INTO sys_permission (id, code, name) KEY (id) VALUES
  (1, 'system:manage', '系统开关管理'),
  (2, 'user:manage', '用户与角色管理'),
  (3, 'route:plan', '路线规划'),
  (4, 'travel:ai', '旅游 AI 问答'),
  (5, 'spot:analyze', '景点 AI 分析'),
  (6, 'trajectory:analyze', '轨迹分析'),
  (7, 'path:complete', '轨迹补全');

MERGE INTO sys_role_permission (role_id, permission_id) KEY (role_id, permission_id) VALUES
  (1, 1), (1, 2), (1, 3), (1, 4), (1, 5), (1, 6), (1, 7),
  (2, 3), (2, 4), (2, 5), (2, 6), (2, 7);

MERGE INTO sys_user (id, username, password, nickname, enabled) KEY (id) VALUES
  (1, 'Step_miao', '$2a$10$fqkd21CxEmoMmOwtSvOt2.BOTYeg11SmVtsqOxjJBcq8JnT/PdHS.', '管理员', 1),
  (2, 'user1', '$2a$10$pTz8B9gPNJM8HGMm4k./VewsFYfeFR3osYf2WOcYf.MQdgzsJ9yTi', '演示用户', 1);

MERGE INTO sys_user_role (user_id, role_id) KEY (user_id, role_id) VALUES
  (1, 1),
  (2, 2);

MERGE INTO sys_config (config_key, config_value) KEY (config_key) VALUES
  ('system.start_open', 'true');
