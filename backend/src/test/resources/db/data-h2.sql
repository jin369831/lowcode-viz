-- ============================================================
-- 测试环境 H2 初始化数据
-- admin 的 password 为 123456 的 BCrypt 哈希（测试登录走内存 demo 用户，不校验此字段）
-- ============================================================

INSERT INTO sys_user (username, password, nickname, status, deleted)
VALUES ('admin', '$2a$10$71yOWgb/lE8RivktFjPzy.bf8G6ze7Y6THlERBg9T6QwEGdTHrOce', '管理员', 1, 0);
