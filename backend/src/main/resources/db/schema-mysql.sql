-- ============================================================
-- 低代码可视化平台 - 系统用户表（MySQL 8.x）
-- 说明：脚手架阶段登录使用 application.yml 中的内存 demo 用户
--       （admin / 123456），本表用于后续接入数据库认证。
--       password 字段为 BCrypt 哈希（明文 123456，仅供开发环境，
--       生产环境请替换为更强密码的哈希）。
-- ============================================================

CREATE TABLE IF NOT EXISTS `sys_user`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`    VARCHAR(64)  NOT NULL COMMENT '登录名',
    `password`    VARCHAR(128) NOT NULL COMMENT 'BCrypt 密码哈希',
    `nickname`    VARCHAR(64)  DEFAULT NULL COMMENT '昵称',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_user_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统用户表';

-- 初始管理员（password 为 123456 的 BCrypt 哈希；当前登录仍走内存 demo 用户）
INSERT INTO `sys_user` (`username`, `password`, `nickname`, `status`, `deleted`)
VALUES ('admin', '$2a$10$71yOWgb/lE8RivktFjPzy.bf8G6ze7Y6THlERBg9T6QwEGdTHrOce', '管理员', 1, 0)
ON DUPLICATE KEY UPDATE `nickname` = VALUES(`nickname`);
