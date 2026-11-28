-- ============================================================
-- P0 一期测试种子数据（H2）
-- 密码明文均为 123456（BCrypt 哈希与原 MySQL 脚本一致）
-- ============================================================

INSERT INTO sys_role (id, code, name, description, builtin, status, deleted, create_by)
VALUES (1, 'ADMIN', '管理员', '系统管理员，拥有全部权限', 1, 1, 0, 'system'),
       (2, 'DESIGNER', '报表设计者', '可设计数据集与页面', 1, 1, 0, 'system'),
       (3, 'VIEWER', '查看者', '仅可查看工作台与页面', 1, 1, 0, 'system');

INSERT INTO sys_user (id, username, password, nickname, email, phone, status, deleted, create_by)
VALUES (1, 'admin', '$2a$10$71yOWgb/lE8RivktFjPzy.bf8G6ze7Y6THlERBg9T6QwEGdTHrOce', '管理员', 'admin@example.com', NULL, 1, 0, 'system'),
       (2, 'designer', '$2a$10$71yOWgb/lE8RivktFjPzy.bf8G6ze7Y6THlERBg9T6QwEGdTHrOce', '设计者', 'designer@example.com', NULL, 1, 0, 'system'),
       (3, 'viewer', '$2a$10$71yOWgb/lE8RivktFjPzy.bf8G6ze7Y6THlERBg9T6QwEGdTHrOce', '查看者', 'viewer@example.com', NULL, 1, 0, 'system');

INSERT INTO sys_user_role (user_id, role_id)
VALUES (1, 1),
       (2, 2),
       (3, 3);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, deleted, create_by)
VALUES (1, 0, '工作台', 'C', '/workbench', 'workbench/index', 'workbench:view', 'DashboardOutlined', 1, 1, 1, 0, 'system'),
       (2, 0, '数据源管理', 'C', '/datasource', 'datasource/index', 'datasource:list', 'DatabaseOutlined', 2, 1, 1, 0, 'system'),
       (3, 0, '数据集', 'C', '/dataset', 'dataset/index', 'dataset:list', 'TableOutlined', 3, 1, 1, 0, 'system'),
       (4, 0, '页面设计', 'C', '/project', 'project/index', 'page:list', 'LayoutOutlined', 4, 1, 1, 0, 'system'),
       (5, 0, '模板市场', 'C', '/template', 'template/index', 'template:list', 'AppstoreOutlined', 5, 1, 1, 0, 'system'),
       (6, 0, '系统管理', 'M', '/system', NULL, NULL, 'SettingOutlined', 6, 1, 1, 0, 'system'),
       (7, 6, '用户管理', 'C', '/system/user', 'system/user/index', 'system:user:list', 'UserOutlined', 1, 1, 1, 0, 'system'),
       (8, 6, '角色管理', 'C', '/system/role', 'system/role/index', 'system:role:list', 'TeamOutlined', 2, 1, 1, 0, 'system'),
       (9, 6, '操作日志', 'C', '/system/log', 'system/log/index', 'system:log:list', 'FileTextOutlined', 3, 0, 1, 0, 'system'),
       (10, 2, '数据源新增', 'F', NULL, NULL, 'datasource:add', NULL, 1, 0, 1, 0, 'system'),
       (11, 2, '数据源修改', 'F', NULL, NULL, 'datasource:edit', NULL, 2, 0, 1, 0, 'system'),
       (12, 2, '数据源删除', 'F', NULL, NULL, 'datasource:remove', NULL, 3, 0, 1, 0, 'system'),
       (13, 2, '数据源测试', 'F', NULL, NULL, 'datasource:test', NULL, 4, 0, 1, 0, 'system'),
       (14, 3, '数据集新增', 'F', NULL, NULL, 'dataset:add', NULL, 1, 0, 1, 0, 'system'),
       (15, 3, '数据集修改', 'F', NULL, NULL, 'dataset:edit', NULL, 2, 0, 1, 0, 'system'),
       (16, 3, '数据集删除', 'F', NULL, NULL, 'dataset:remove', NULL, 3, 0, 1, 0, 'system'),
       (17, 4, '页面新增', 'F', NULL, NULL, 'page:add', NULL, 1, 0, 1, 0, 'system'),
       (18, 4, '页面修改', 'F', NULL, NULL, 'page:edit', NULL, 2, 0, 1, 0, 'system'),
       (19, 4, '页面删除', 'F', NULL, NULL, 'page:remove', NULL, 3, 0, 1, 0, 'system'),
       (20, 4, '页面发布', 'F', NULL, NULL, 'page:publish', NULL, 4, 0, 1, 0, 'system'),
       (21, 4, '设计器访问', 'F', NULL, NULL, 'designer:view', NULL, 5, 0, 1, 0, 'system'),
       (22, 7, '用户新增', 'F', NULL, NULL, 'system:user:add', NULL, 1, 0, 1, 0, 'system'),
       (23, 7, '用户修改', 'F', NULL, NULL, 'system:user:edit', NULL, 2, 0, 1, 0, 'system'),
       (24, 7, '用户删除', 'F', NULL, NULL, 'system:user:remove', NULL, 3, 0, 1, 0, 'system'),
       (25, 7, '重置密码', 'F', NULL, NULL, 'system:user:resetPwd', NULL, 4, 0, 1, 0, 'system'),
       (26, 8, '角色新增', 'F', NULL, NULL, 'system:role:add', NULL, 1, 0, 1, 0, 'system'),
       (27, 8, '角色修改', 'F', NULL, NULL, 'system:role:edit', NULL, 2, 0, 1, 0, 'system'),
       (28, 8, '角色删除', 'F', NULL, NULL, 'system:role:remove', NULL, 3, 0, 1, 0, 'system'),
       (29, 6, '字典管理', 'C', '/system/dict', 'system/dict/index', 'system:dict:list', 'BookOutlined', 4, 0, 1, 0, 'system'),
       (30, 4, '分享查看', 'F', NULL, NULL, 'share:list', NULL, 6, 0, 1, 0, 'system'),
       (31, 4, '分享新增', 'F', NULL, NULL, 'share:add', NULL, 7, 0, 1, 0, 'system'),
       (32, 4, '分享修改', 'F', NULL, NULL, 'share:edit', NULL, 8, 0, 1, 0, 'system'),
       (33, 4, '分享删除', 'F', NULL, NULL, 'share:remove', NULL, 9, 0, 1, 0, 'system'),
       (34, 9, '日志清空', 'BUTTON', NULL, NULL, 'system:log:remove', NULL, 1, 0, 1, 0, 'system'),
       (35, 29, '字典新增', 'BUTTON', NULL, NULL, 'system:dict:add', NULL, 1, 0, 1, 0, 'system'),
       (36, 29, '字典修改', 'BUTTON', NULL, NULL, 'system:dict:edit', NULL, 2, 0, 1, 0, 'system'),
       (37, 29, '字典删除', 'BUTTON', NULL, NULL, 'system:dict:remove', NULL, 3, 0, 1, 0, 'system'),
       (38, 6, '参数配置', 'C', '/system/config', 'system/config/index', 'system:config:list', 'ControlOutlined', 5, 1, 1, 0, 'system'),
       (39, 38, '参数新增', 'BUTTON', NULL, NULL, 'system:config:add', NULL, 1, 0, 1, 0, 'system'),
       (40, 38, '参数修改', 'BUTTON', NULL, NULL, 'system:config:edit', NULL, 2, 0, 1, 0, 'system'),
       (41, 38, '参数删除', 'BUTTON', NULL, NULL, 'system:config:remove', NULL, 3, 0, 1, 0, 'system'),
       (42, 8, '菜单查看', 'BUTTON', NULL, NULL, 'system:menu:list', NULL, 4, 0, 1, 0, 'system'),
       (43, 5, '模板新增', 'BUTTON', NULL, NULL, 'template:add', NULL, 1, 0, 1, 0, 'system'),
       (44, 5, '模板修改', 'BUTTON', NULL, NULL, 'template:edit', NULL, 2, 0, 1, 0, 'system'),
       (45, 5, '模板删除', 'BUTTON', NULL, NULL, 'template:remove', NULL, 3, 0, 1, 0, 'system'),
       (46, 5, '模板分类管理', 'BUTTON', NULL, NULL, 'template:category:manage', NULL, 4, 0, 1, 0, 'system');

-- ADMIN：全部权限
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, id FROM sys_menu;

-- DESIGNER：工作台、数据源查看/测试、数据集、页面、设计器、模板
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 2, id FROM sys_menu
WHERE perms IN ('workbench:view', 'datasource:list', 'datasource:test', 'dataset:list', 'dataset:add',
                'dataset:edit', 'dataset:remove', 'page:list', 'page:add', 'page:edit', 'page:remove',
                'page:publish', 'designer:view', 'template:list', 'template:add', 'template:edit',
                'template:remove',
                'share:list', 'share:add', 'share:edit', 'share:remove');

-- VIEWER：工作台、页面查看、模板市场浏览
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 3, id FROM sys_menu
WHERE perms IN ('workbench:view', 'page:list', 'template:list');

-- P0 五期：参数配置种子（与 schema-mysql.sql 保持一致）
INSERT INTO sys_config (id, config_name, config_key, config_value, config_type, remark, deleted, create_by)
VALUES (1, '平台名称', 'system.name', '低代码数据可视化平台', 'SYSTEM', '系统展示名称', 0, 'system'),
       (2, '分享默认有效天数', 'share.default.expire.days', '7', 'BIZ', '新建分享链接的默认有效期天数', 0, 'system'),
       (3, '查看端自动刷新秒数', 'view.auto.refresh.seconds', '60', 'BIZ', '查看端页面自动刷新间隔（秒）', 0, 'system');
