-- ============================================================
-- 低代码可视化平台 - P0 一期数据库脚本（MySQL 8.x）
-- 说明：
--   1. 用户密码统一使用 BCrypt；种子账号 admin/designer/viewer 密码均为 123456
--   2. 数据源密码使用 AES（密钥 app.crypto.aes-key）加密后存 password_cipher
--   3. 审计字段 create_by/create_time/update_by/update_time 由 MyBatis-Plus 自动填充
--   4. 逻辑删除：deleted 0-正常，1-已删除
-- ============================================================

SET NAMES utf8mb4;

-- ------------------------------------------------------------
-- 系统用户
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_user`
(
    `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`        VARCHAR(64)  NOT NULL COMMENT '登录名',
    `password`        VARCHAR(128) NOT NULL COMMENT 'BCrypt 密码哈希',
    `nickname`        VARCHAR(64)  DEFAULT NULL COMMENT '昵称',
    `email`           VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
    `phone`           VARCHAR(32)  DEFAULT NULL COMMENT '手机号',
    `avatar`          VARCHAR(255) DEFAULT NULL COMMENT '头像地址',
    `status`          TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `last_login_time` DATETIME     DEFAULT NULL COMMENT '最后登录时间',
    `deleted`         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`       VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`       VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_user_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统用户表';

-- ------------------------------------------------------------
-- 系统角色
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_role`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `code`        VARCHAR(64)  NOT NULL COMMENT '角色编码，如 ADMIN',
    `name`        VARCHAR(64)  NOT NULL COMMENT '角色名称',
    `description` VARCHAR(255) DEFAULT NULL COMMENT '描述',
    `builtin`     TINYINT      NOT NULL DEFAULT 0 COMMENT '是否内置：1-是，0-否',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`   VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_code` (`code`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统角色表';

-- ------------------------------------------------------------
-- 用户-角色关联
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_user_role`
(
    `id`      BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id` BIGINT NOT NULL COMMENT '用户 id',
    `role_id` BIGINT NOT NULL COMMENT '角色 id',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_user_role` (`user_id`, `role_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='用户角色关联表';

-- ------------------------------------------------------------
-- 菜单/权限
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_menu`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `parent_id`   BIGINT       NOT NULL DEFAULT 0 COMMENT '父级 id，0 表示顶级',
    `name`        VARCHAR(64)  NOT NULL COMMENT '菜单名称',
    `type`        VARCHAR(16)  NOT NULL DEFAULT 'C' COMMENT '类型：M-目录，C-菜单，F-按钮，BUTTON-按钮（P0 五期）',
    `path`        VARCHAR(255) DEFAULT NULL COMMENT '路由地址',
    `component`   VARCHAR(255) DEFAULT NULL COMMENT '前端组件路径',
    `perms`       VARCHAR(128) DEFAULT NULL COMMENT '权限标识，如 system:user:list',
    `icon`        VARCHAR(64)  DEFAULT NULL COMMENT '图标',
    `sort`        INT          NOT NULL DEFAULT 0 COMMENT '排序',
    `visible`     TINYINT      NOT NULL DEFAULT 1 COMMENT '是否显示：1-显示，0-隐藏',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`   VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='菜单权限表';

-- ------------------------------------------------------------
-- 角色-菜单关联
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_role_menu`
(
    `id`      BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `role_id` BIGINT NOT NULL COMMENT '角色 id',
    `menu_id` BIGINT NOT NULL COMMENT '菜单 id',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_menu` (`role_id`, `menu_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='角色菜单关联表';

-- ------------------------------------------------------------
-- 数据源
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `ds_datasource`
(
    `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`            VARCHAR(64)  NOT NULL COMMENT '数据源名称',
    `type`            VARCHAR(32)  NOT NULL DEFAULT 'MYSQL' COMMENT '类型，当前仅 MYSQL',
    `host`            VARCHAR(128) NOT NULL COMMENT '主机',
    `port`            INT          NOT NULL COMMENT '端口',
    `database_name`   VARCHAR(128) NOT NULL COMMENT '数据库名',
    `username`        VARCHAR(128) NOT NULL COMMENT '连接用户名',
    `password_cipher` VARCHAR(512) DEFAULT NULL COMMENT 'AES 加密后的密码，禁止明文存储',
    `pool_max`        INT          NOT NULL DEFAULT 10 COMMENT '连接池最大连接数',
    `pool_timeout`    INT          NOT NULL DEFAULT 30 COMMENT '连接池超时时间（秒）',
    `status`          TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `remark`          VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `last_check_time` DATETIME     DEFAULT NULL COMMENT '最近一次连接测试时间',
    `last_check_ok`   TINYINT      DEFAULT NULL COMMENT '最近一次连接测试是否成功：1-成功，0-失败',
    `deleted`         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`       VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`       VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='数据源表';

-- ------------------------------------------------------------
-- 数据集（P0 二期）：SQL 数据集，字段/参数由后端整体重建
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `ds_dataset`
(
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`          VARCHAR(64)  NOT NULL COMMENT '数据集名称',
    `datasource_id` BIGINT       NOT NULL COMMENT '关联数据源 id',
    `sql_text`      TEXT COMMENT '只读 SQL（单条 SELECT/WITH）',
    `description`   VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `filter_rules`  TEXT COMMENT '数据过滤规则 JSON 数组，NULL 表示无规则',
    `status`        TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`     VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='数据集表';

-- P1 数据过滤：存量库补 filter_rules 列（MySQL 不支持 ADD COLUMN IF NOT EXISTS，用动态 SQL 幂等处理）
SET @ds_dataset_filter_rules_exists := (SELECT COUNT(*)
                                        FROM information_schema.COLUMNS
                                        WHERE TABLE_SCHEMA = DATABASE()
                                          AND TABLE_NAME = 'ds_dataset'
                                          AND COLUMN_NAME = 'filter_rules');
SET @ds_dataset_filter_rules_sql := IF(@ds_dataset_filter_rules_exists = 0,
                                       'ALTER TABLE ds_dataset ADD COLUMN filter_rules TEXT COMMENT ''数据过滤规则 JSON 数组'' AFTER description',
                                       'SELECT 1');
PREPARE ds_dataset_filter_rules_stmt FROM @ds_dataset_filter_rules_sql;
EXECUTE ds_dataset_filter_rules_stmt;
DEALLOCATE PREPARE ds_dataset_filter_rules_stmt;

CREATE TABLE IF NOT EXISTS `ds_dataset_field`
(
    `id`           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dataset_id`   BIGINT      NOT NULL COMMENT '数据集 id',
    `column_name`  VARCHAR(64) NOT NULL COMMENT 'SQL 结果列名',
    `column_label` VARCHAR(64) DEFAULT NULL COMMENT '展示名，默认同 column_name',
    `data_type`    VARCHAR(32) DEFAULT NULL COMMENT 'string/number/date/boolean',
    `field_role`   VARCHAR(16) DEFAULT NULL COMMENT 'DIMENSION 维度 / MEASURE 指标',
    `format`       VARCHAR(32) DEFAULT NULL COMMENT '格式化：number/percent/date/datetime',
    `sort_no`      INT         NOT NULL DEFAULT 0 COMMENT '顺序',
    `deleted`      TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='数据集字段元数据表';

CREATE TABLE IF NOT EXISTS `ds_dataset_param`
(
    `id`            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dataset_id`    BIGINT      NOT NULL COMMENT '数据集 id',
    `param_name`    VARCHAR(64) NOT NULL COMMENT '参数名，:name 占位，字母数字下划线',
    `param_label`   VARCHAR(64) DEFAULT NULL COMMENT '展示名',
    `param_type`    VARCHAR(16) DEFAULT NULL COMMENT 'STRING/NUMBER/DATE',
    `default_value` VARCHAR(255) DEFAULT NULL COMMENT '默认值',
    `required`      TINYINT     NOT NULL DEFAULT 0 COMMENT '是否必填：1-是，0-否',
    `sort_no`       INT         NOT NULL DEFAULT 0 COMMENT '顺序',
    `deleted`       TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='数据集参数表';

-- ------------------------------------------------------------
-- 可视化页面与组件（P0 三期）：组件随页面整体重建
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `viz_page`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        VARCHAR(64)  NOT NULL COMMENT '页面名称',
    `description` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `canvas_json` TEXT COMMENT '设计稿尺寸与背景 JSON',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `version`     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`   VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='可视化页面表';

-- P0 架构加固：存量库补乐观锁版本列（MySQL 不支持 ADD COLUMN IF NOT EXISTS，用动态 SQL 幂等处理）
SET @viz_page_version_exists := (SELECT COUNT(*)
                                 FROM information_schema.COLUMNS
                                 WHERE TABLE_SCHEMA = DATABASE()
                                   AND TABLE_NAME = 'viz_page'
                                   AND COLUMN_NAME = 'version');
SET @viz_page_version_sql := IF(@viz_page_version_exists = 0,
                                'ALTER TABLE viz_page ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本号'' AFTER status',
                                'SELECT 1');
PREPARE viz_page_version_stmt FROM @viz_page_version_sql;
EXECUTE viz_page_version_stmt;
DEALLOCATE PREPARE viz_page_version_stmt;

CREATE TABLE IF NOT EXISTS `viz_component`
(
    `id`         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `page_id`    BIGINT      NOT NULL COMMENT '所属页面 id',
    `uid`        VARCHAR(64) NOT NULL COMMENT '前端生成的组件唯一键，页面内唯一',
    `comp_type`  VARCHAR(16) NOT NULL COMMENT 'BAR/LINE/PIE/TABLE/TEXT/IMAGE/STAT',
    `name`       VARCHAR(64) DEFAULT NULL COMMENT '组件显示名',
    `x`          INT         NOT NULL DEFAULT 0 COMMENT '画布横坐标（px）',
    `y`          INT         NOT NULL DEFAULT 0 COMMENT '画布纵坐标（px）',
    `w`          INT         NOT NULL DEFAULT 0 COMMENT '宽度（px）',
    `h`          INT         NOT NULL DEFAULT 0 COMMENT '高度（px）',
    `z_index`    INT         NOT NULL DEFAULT 0 COMMENT '层级',
    `props_json` TEXT COMMENT '样式与展示配置 JSON',
    `data_json`  TEXT COMMENT '数据绑定 JSON',
    `sort_no`    INT         NOT NULL DEFAULT 0 COMMENT '顺序',
    `deleted`    TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`  VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    `create_time` DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`  VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    `update_time` DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_viz_component_page` (`page_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='页面组件实例表';

-- ------------------------------------------------------------
-- 页面发布快照（版本）与分享链接（P0 四期）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `viz_page_version`
(
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `page_id`       BIGINT       NOT NULL COMMENT '页面 id',
    `version_no`    INT          NOT NULL COMMENT '页面内递增版本号，从 1 开始',
    `snapshot_json` LONGTEXT COMMENT '发布时刻整页快照 {page:{...},components:[...]}',
    `remark`        VARCHAR(255) DEFAULT NULL COMMENT '发布备注',
    `published_by`  BIGINT       DEFAULT NULL COMMENT '发布人用户 id',
    `published_at`  DATETIME     DEFAULT NULL COMMENT '发布时间',
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`     VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_page_version` (`page_id`, `version_no`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='页面发布版本表';

CREATE TABLE IF NOT EXISTS `viz_share`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `page_id`     BIGINT       NOT NULL COMMENT '页面 id',
    `version_id`  BIGINT       NOT NULL COMMENT '固定的发布版本 id',
    `token`       VARCHAR(64)  NOT NULL COMMENT '随机 URL-safe 访问令牌，全局唯一',
    `access_mode` VARCHAR(16)  NOT NULL DEFAULT 'PUBLIC' COMMENT '访问模式：PUBLIC/PASSWORD',
    `password`    VARCHAR(128) DEFAULT NULL COMMENT 'PASSWORD 模式的 BCrypt 密码哈希',
    `expire_at`   DATETIME     DEFAULT NULL COMMENT '过期时间，NULL 表示永久',
    `enabled`     TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `view_count`  BIGINT       NOT NULL DEFAULT 0 COMMENT '成功访问次数',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`   VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_share_token` (`token`),
    KEY `idx_share_page` (`page_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='页面分享链接表';

-- ------------------------------------------------------------
-- P1 模板市场：模板分类、模板、收藏
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `viz_template_category`
(
    `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        VARCHAR(64) NOT NULL COMMENT '分类名称',
    `sort`        INT         NOT NULL DEFAULT 0 COMMENT '排序值，越小越靠前',
    `status`      TINYINT     NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `deleted`     TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`   VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    `create_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    `update_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_template_category_name` (`name`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='模板分类表';

CREATE TABLE IF NOT EXISTS `viz_template`
(
    `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`           VARCHAR(128) NOT NULL COMMENT '模板名称',
    `type`           VARCHAR(16)  NOT NULL COMMENT '模板类型：PAGE/COMPONENT',
    `category_id`    BIGINT       DEFAULT NULL COMMENT '分类 id',
    `description`    VARCHAR(500) DEFAULT NULL COMMENT '模板描述',
    `tags`           VARCHAR(200) DEFAULT NULL COMMENT '标签，逗号分隔',
    `snapshot_json`  LONGTEXT COMMENT '快照 {schemaVersion,page,components}',
    `datasets_json`  TEXT COMMENT '引用数据集清单 [{datasetId,datasetName,datasourceType,datasourceName}]',
    `source_page_id` BIGINT       DEFAULT NULL COMMENT '来源页面 id',
    `builtin`        TINYINT      NOT NULL DEFAULT 0 COMMENT '是否内置：1-是，0-否',
    `status`         TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-已上架，0-已下架',
    `use_count`      INT          NOT NULL DEFAULT 0 COMMENT '被使用次数',
    `deleted`        TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`      VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`      VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_template_category` (`category_id`),
    KEY `idx_template_type_status` (`type`, `status`),
    KEY `idx_template_name` (`name`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='可视化模板表';

CREATE TABLE IF NOT EXISTS `viz_template_favorite`
(
    `id`          BIGINT    NOT NULL AUTO_INCREMENT COMMENT '主键',
    `template_id` BIGINT    NOT NULL COMMENT '模板 id',
    `user_id`     BIGINT    NOT NULL COMMENT '用户 id',
    `create_time` DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_template_user` (`template_id`, `user_id`),
    KEY `idx_template_favorite_user` (`user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='模板收藏表';

-- ------------------------------------------------------------
-- P0 五期：登录日志、操作日志、字典、参数配置
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_login_log`
(
    `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`   VARCHAR(64)  DEFAULT NULL COMMENT '登录名（失败时记录输入值，不记录密码）',
    `ip`         VARCHAR(64)  DEFAULT NULL COMMENT '客户端 IP',
    `user_agent` VARCHAR(512) DEFAULT NULL COMMENT '浏览器 UA，截断 512',
    `status`     TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：0-成功，1-失败',
    `message`    VARCHAR(255) DEFAULT NULL COMMENT '成功为登录成功，失败为业务提示',
    `login_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登录时间',
    PRIMARY KEY (`id`),
    KEY `idx_login_time` (`login_time`),
    KEY `idx_login_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='登录日志表';

CREATE TABLE IF NOT EXISTS `sys_oper_log`
(
    `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `title`          VARCHAR(64)  DEFAULT NULL COMMENT '模块标题，取自注解',
    `business_type`  VARCHAR(16)  DEFAULT NULL COMMENT 'OTHER/INSERT/UPDATE/DELETE/GRANT/EXPORT/IMPORT',
    `method`         VARCHAR(255) DEFAULT NULL COMMENT '类名#方法名',
    `request_method` VARCHAR(8)   DEFAULT NULL COMMENT 'GET/POST/PUT/DELETE',
    `request_uri`    VARCHAR(255) DEFAULT NULL COMMENT '请求路径',
    `oper_name`      VARCHAR(64)  DEFAULT NULL COMMENT '操作人，未登录为 anonymous',
    `oper_ip`        VARCHAR(64)  DEFAULT NULL COMMENT '客户端 IP',
    `oper_param`     TEXT COMMENT '请求参数 JSON（密码字段 ******，超 2000 截断）',
    `json_result`    TEXT COMMENT '响应体（超 2000 截断）',
    `status`         TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：0-成功，1-失败',
    `error_msg`      VARCHAR(500) DEFAULT NULL COMMENT '失败异常摘要',
    `cost_ms`        BIGINT       NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
    `oper_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (`id`),
    KEY `idx_oper_time` (`oper_time`),
    KEY `idx_oper_title` (`title`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='操作日志表';

CREATE TABLE IF NOT EXISTS `sys_dict_type`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dict_name`   VARCHAR(100) NOT NULL COMMENT '字典名称',
    `dict_type`   VARCHAR(100) NOT NULL COMMENT '字典类型编码，唯一',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `remark`      VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`   VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_type` (`dict_type`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='字典类型表';

CREATE TABLE IF NOT EXISTS `sys_dict_data`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dict_type`   VARCHAR(100) NOT NULL COMMENT '所属字典类型',
    `dict_label`  VARCHAR(100) NOT NULL COMMENT '字典标签',
    `dict_value`  VARCHAR(100) NOT NULL COMMENT '字典键值',
    `dict_sort`   INT          NOT NULL DEFAULT 0 COMMENT '排序',
    `tag_type`    VARCHAR(16)  DEFAULT NULL COMMENT '标签样式：空/success/info/warning/danger',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `remark`      VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`   VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_dict_data_type` (`dict_type`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='字典数据表';

CREATE TABLE IF NOT EXISTS `sys_config`
(
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `config_name`  VARCHAR(100) NOT NULL COMMENT '参数名称',
    `config_key`   VARCHAR(100) NOT NULL COMMENT '参数键名，唯一',
    `config_value` VARCHAR(500) DEFAULT NULL COMMENT '参数键值',
    `config_type`  VARCHAR(16)  DEFAULT 'SYSTEM' COMMENT '类型：SYSTEM/BIZ',
    `remark`       VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-正常，1-已删除',
    `create_by`    VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_config_key` (`config_key`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='参数配置表';

-- 存量库若已按旧结构建过 sys_menu，这里补齐 type 列宽（支持 BUTTON）
ALTER TABLE `sys_menu` MODIFY COLUMN `type` VARCHAR(16) NOT NULL DEFAULT 'C' COMMENT '类型：M-目录，C-菜单，F/BUTTON-按钮';

-- ============================================================
-- 种子数据
-- 密码明文均为 123456（BCrypt 哈希见下）；生产环境请替换
-- ============================================================

INSERT INTO `sys_role` (`id`, `code`, `name`, `description`, `builtin`, `status`, `deleted`, `create_by`)
VALUES (1, 'ADMIN', '管理员', '系统管理员，拥有全部权限', 1, 1, 0, 'system'),
       (2, 'DESIGNER', '报表设计者', '可设计数据集与页面', 1, 1, 0, 'system'),
       (3, 'VIEWER', '查看者', '仅可查看工作台与页面', 1, 1, 0, 'system')
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `description` = VALUES(`description`), `builtin` = 1;

INSERT INTO `sys_user` (`id`, `username`, `password`, `nickname`, `email`, `phone`, `status`, `deleted`, `create_by`)
VALUES (1, 'admin', '$2a$10$71yOWgb/lE8RivktFjPzy.bf8G6ze7Y6THlERBg9T6QwEGdTHrOce', '管理员', 'admin@example.com', NULL, 1, 0, 'system'),
       (2, 'designer', '$2a$10$71yOWgb/lE8RivktFjPzy.bf8G6ze7Y6THlERBg9T6QwEGdTHrOce', '设计者', 'designer@example.com', NULL, 1, 0, 'system'),
       (3, 'viewer', '$2a$10$71yOWgb/lE8RivktFjPzy.bf8G6ze7Y6THlERBg9T6QwEGdTHrOce', '查看者', 'viewer@example.com', NULL, 1, 0, 'system')
ON DUPLICATE KEY UPDATE `nickname` = VALUES(`nickname`), `email` = VALUES(`email`), `status` = 1;

INSERT IGNORE INTO `sys_user_role` (`user_id`, `role_id`)
VALUES (1, 1),
       (2, 2),
       (3, 3);

-- 菜单：目录/页面（M/C）
INSERT INTO `sys_menu` (`id`, `parent_id`, `name`, `type`, `path`, `component`, `perms`, `icon`, `sort`, `visible`, `status`, `deleted`, `create_by`)
VALUES (1, 0, '工作台', 'C', '/workbench', 'workbench/index', 'workbench:view', 'DashboardOutlined', 1, 1, 1, 0, 'system'),
       (2, 0, '数据源管理', 'C', '/datasource', 'datasource/index', 'datasource:list', 'DatabaseOutlined', 2, 1, 1, 0, 'system'),
       (3, 0, '数据集', 'C', '/dataset', 'dataset/index', 'dataset:list', 'TableOutlined', 3, 1, 1, 0, 'system'),
       (4, 0, '页面设计', 'C', '/project', 'project/index', 'page:list', 'LayoutOutlined', 4, 1, 1, 0, 'system'),
       (5, 0, '模板市场', 'C', '/template', 'template/index', 'template:list', 'AppstoreOutlined', 5, 1, 1, 0, 'system'),
       (6, 0, '系统管理', 'M', '/system', NULL, NULL, 'SettingOutlined', 6, 1, 1, 0, 'system'),
       (7, 6, '用户管理', 'C', '/system/user', 'system/user/index', 'system:user:list', 'UserOutlined', 1, 1, 1, 0, 'system'),
       (8, 6, '角色管理', 'C', '/system/role', 'system/role/index', 'system:role:list', 'TeamOutlined', 2, 1, 1, 0, 'system'),
       (9, 6, '操作日志', 'C', '/system/log', 'system/log/index', 'system:log:list', 'FileTextOutlined', 3, 0, 1, 0, 'system'),
       (29, 6, '字典管理', 'C', '/system/dict', 'system/dict/index', 'system:dict:list', 'BookOutlined', 4, 0, 1, 0, 'system'),
       (38, 6, '参数配置', 'C', '/system/config', 'system/config/index', 'system:config:list', 'ControlOutlined', 5, 0, 1, 0, 'system')
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `perms` = VALUES(`perms`);

-- 菜单：按钮权限（F）
INSERT INTO `sys_menu` (`id`, `parent_id`, `name`, `type`, `perms`, `sort`, `visible`, `status`, `deleted`, `create_by`)
VALUES (10, 2, '数据源新增', 'F', 'datasource:add', 1, 0, 1, 0, 'system'),
       (11, 2, '数据源修改', 'F', 'datasource:edit', 2, 0, 1, 0, 'system'),
       (12, 2, '数据源删除', 'F', 'datasource:remove', 3, 0, 1, 0, 'system'),
       (13, 2, '数据源测试', 'F', 'datasource:test', 4, 0, 1, 0, 'system'),
       (14, 3, '数据集新增', 'F', 'dataset:add', 1, 0, 1, 0, 'system'),
       (15, 3, '数据集修改', 'F', 'dataset:edit', 2, 0, 1, 0, 'system'),
       (16, 3, '数据集删除', 'F', 'dataset:remove', 3, 0, 1, 0, 'system'),
       (17, 4, '页面新增', 'F', 'page:add', 1, 0, 1, 0, 'system'),
       (18, 4, '页面修改', 'F', 'page:edit', 2, 0, 1, 0, 'system'),
       (19, 4, '页面删除', 'F', 'page:remove', 3, 0, 1, 0, 'system'),
       (20, 4, '页面发布', 'F', 'page:publish', 4, 0, 1, 0, 'system'),
       (21, 4, '设计器访问', 'F', 'designer:view', 5, 0, 1, 0, 'system'),
       (22, 7, '用户新增', 'F', 'system:user:add', 1, 0, 1, 0, 'system'),
       (23, 7, '用户修改', 'F', 'system:user:edit', 2, 0, 1, 0, 'system'),
       (24, 7, '用户删除', 'F', 'system:user:remove', 3, 0, 1, 0, 'system'),
       (25, 7, '重置密码', 'F', 'system:user:resetPwd', 4, 0, 1, 0, 'system'),
       (26, 8, '角色新增', 'F', 'system:role:add', 1, 0, 1, 0, 'system'),
       (27, 8, '角色修改', 'F', 'system:role:edit', 2, 0, 1, 0, 'system'),
       (28, 8, '角色删除', 'F', 'system:role:remove', 3, 0, 1, 0, 'system'),
       (30, 4, '分享查看', 'F', 'share:list', 6, 0, 1, 0, 'system'),
       (31, 4, '分享新增', 'F', 'share:add', 7, 0, 1, 0, 'system'),
       (32, 4, '分享修改', 'F', 'share:edit', 8, 0, 1, 0, 'system'),
       (33, 4, '分享删除', 'F', 'share:remove', 9, 0, 1, 0, 'system'),
       (34, 9, '日志清空', 'BUTTON', 'system:log:remove', 1, 0, 1, 0, 'system'),
       (35, 29, '字典新增', 'BUTTON', 'system:dict:add', 1, 0, 1, 0, 'system'),
       (36, 29, '字典修改', 'BUTTON', 'system:dict:edit', 2, 0, 1, 0, 'system'),
       (37, 29, '字典删除', 'BUTTON', 'system:dict:remove', 3, 0, 1, 0, 'system'),
       (39, 38, '参数新增', 'BUTTON', 'system:config:add', 1, 0, 1, 0, 'system'),
       (40, 38, '参数修改', 'BUTTON', 'system:config:edit', 2, 0, 1, 0, 'system'),
       (41, 38, '参数删除', 'BUTTON', 'system:config:remove', 3, 0, 1, 0, 'system'),
       (42, 8, '菜单查看', 'BUTTON', 'system:menu:list', 4, 0, 1, 0, 'system'),
       (43, 5, '模板新增', 'BUTTON', 'template:add', 1, 0, 1, 0, 'system'),
       (44, 5, '模板修改', 'BUTTON', 'template:edit', 2, 0, 1, 0, 'system'),
       (45, 5, '模板删除', 'BUTTON', 'template:remove', 3, 0, 1, 0, 'system'),
       (46, 5, '模板分类管理', 'BUTTON', 'template:category:manage', 4, 0, 1, 0, 'system')
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `perms` = VALUES(`perms`);

-- ADMIN：全部权限
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT 1, `id` FROM `sys_menu` WHERE `deleted` = 0;

-- DESIGNER：工作台、数据源查看/测试、数据集、页面、设计器、模板
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT 2, `id` FROM `sys_menu`
WHERE `deleted` = 0
  AND (`perms` IN ('workbench:view', 'datasource:list', 'datasource:test', 'dataset:list', 'dataset:add',
                   'dataset:edit', 'dataset:remove', 'page:list', 'page:add', 'page:edit', 'page:remove',
                   'page:publish', 'designer:view', 'template:list', 'template:add', 'template:edit',
                   'template:remove',
                   'share:list', 'share:add', 'share:edit', 'share:remove'));

-- VIEWER：工作台、页面查看
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT 3, `id` FROM `sys_menu`
WHERE `deleted` = 0
  AND `perms` IN ('workbench:view', 'page:list', 'template:list');

-- P0 五期：参数配置种子
INSERT INTO `sys_config` (`id`, `config_name`, `config_key`, `config_value`, `config_type`, `remark`, `deleted`, `create_by`)
VALUES (1, '平台名称', 'system.name', '低代码数据可视化平台', 'SYSTEM', '系统展示名称', 0, 'system'),
       (2, '分享默认有效天数', 'share.default.expire.days', '7', 'BIZ', '新建分享链接的默认有效期天数', 0, 'system'),
       (3, '查看端自动刷新秒数', 'view.auto.refresh.seconds', '60', 'BIZ', '查看端页面自动刷新间隔（秒）', 0, 'system')
ON DUPLICATE KEY UPDATE `config_name` = VALUES(`config_name`), `config_value` = VALUES(`config_value`);
