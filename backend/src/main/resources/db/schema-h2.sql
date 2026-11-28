-- ============================================================
-- P0 一期测试库脚本（H2，MySQL 兼容模式）
-- 与 schema-mysql.sql 保持结构一致，仅去掉 MySQL 专属语法
-- ============================================================

DROP TABLE IF EXISTS viz_template_favorite;
DROP TABLE IF EXISTS viz_template;
DROP TABLE IF EXISTS viz_template_category;
DROP TABLE IF EXISTS sys_login_log;
DROP TABLE IF EXISTS sys_oper_log;
DROP TABLE IF EXISTS sys_dict_data;
DROP TABLE IF EXISTS sys_dict_type;
DROP TABLE IF EXISTS sys_config;
DROP TABLE IF EXISTS viz_share;
DROP TABLE IF EXISTS viz_page_version;
DROP TABLE IF EXISTS viz_component;
DROP TABLE IF EXISTS viz_page;
DROP TABLE IF EXISTS ds_dataset_param;
DROP TABLE IF EXISTS ds_dataset_field;
DROP TABLE IF EXISTS ds_dataset;
DROP TABLE IF EXISTS sys_role_menu;
DROP TABLE IF EXISTS sys_user_role;
DROP TABLE IF EXISTS sys_menu;
DROP TABLE IF EXISTS sys_role;
DROP TABLE IF EXISTS sys_user;
DROP TABLE IF EXISTS ds_datasource;

CREATE TABLE sys_user
(
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    username        VARCHAR(64)  NOT NULL,
    password        VARCHAR(128) NOT NULL,
    nickname        VARCHAR(64)  DEFAULT NULL,
    email           VARCHAR(128) DEFAULT NULL,
    phone           VARCHAR(32)  DEFAULT NULL,
    avatar          VARCHAR(255) DEFAULT NULL,
    status          TINYINT      NOT NULL DEFAULT 1,
    last_login_time TIMESTAMP    DEFAULT NULL,
    deleted         TINYINT      NOT NULL DEFAULT 0,
    create_by       VARCHAR(64)  DEFAULT NULL,
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by       VARCHAR(64)  DEFAULT NULL,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_sys_user_username UNIQUE (username)
);

CREATE TABLE sys_role
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    description VARCHAR(255) DEFAULT NULL,
    builtin     TINYINT      NOT NULL DEFAULT 0,
    status      TINYINT      NOT NULL DEFAULT 1,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    create_by   VARCHAR(64)  DEFAULT NULL,
    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by   VARCHAR(64)  DEFAULT NULL,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_sys_role_code UNIQUE (code)
);

CREATE TABLE sys_user_role
(
    id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    CONSTRAINT uk_sys_user_role UNIQUE (user_id, role_id)
);

CREATE TABLE sys_menu
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    parent_id   BIGINT       NOT NULL DEFAULT 0,
    name        VARCHAR(64)  NOT NULL,
    type        VARCHAR(16)  NOT NULL DEFAULT 'C',
    path        VARCHAR(255) DEFAULT NULL,
    component   VARCHAR(255) DEFAULT NULL,
    perms       VARCHAR(128) DEFAULT NULL,
    icon        VARCHAR(64)  DEFAULT NULL,
    sort        INT          NOT NULL DEFAULT 0,
    visible     TINYINT      NOT NULL DEFAULT 1,
    status      TINYINT      NOT NULL DEFAULT 1,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    create_by   VARCHAR(64)  DEFAULT NULL,
    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by   VARCHAR(64)  DEFAULT NULL,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE sys_role_menu
(
    id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_id BIGINT NOT NULL,
    menu_id BIGINT NOT NULL,
    CONSTRAINT uk_sys_role_menu UNIQUE (role_id, menu_id)
);

CREATE TABLE ds_datasource
(
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    name            VARCHAR(64)  NOT NULL,
    type            VARCHAR(32)  NOT NULL DEFAULT 'MYSQL',
    host            VARCHAR(128) NOT NULL,
    port            INT          NOT NULL,
    database_name   VARCHAR(128) NOT NULL,
    username        VARCHAR(128) NOT NULL,
    password_cipher VARCHAR(512) DEFAULT NULL,
    pool_max        INT          NOT NULL DEFAULT 10,
    pool_timeout    INT          NOT NULL DEFAULT 30,
    status          TINYINT      NOT NULL DEFAULT 1,
    remark          VARCHAR(255) DEFAULT NULL,
    last_check_time TIMESTAMP    DEFAULT NULL,
    last_check_ok   TINYINT      DEFAULT NULL,
    deleted         TINYINT      NOT NULL DEFAULT 0,
    create_by       VARCHAR(64)  DEFAULT NULL,
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by       VARCHAR(64)  DEFAULT NULL,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- P0 二期：数据集（SQL 数据集，字段与参数整体重建）
CREATE TABLE ds_dataset
(
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(64)  NOT NULL,
    datasource_id BIGINT       NOT NULL,
    sql_text      TEXT,
    description   VARCHAR(255) DEFAULT NULL,
    filter_rules  TEXT,
    status        TINYINT      NOT NULL DEFAULT 1,
    deleted       TINYINT      NOT NULL DEFAULT 0,
    create_by     VARCHAR(64)  DEFAULT NULL,
    create_time   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by     VARCHAR(64)  DEFAULT NULL,
    update_time   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ds_dataset_field
(
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    dataset_id   BIGINT      NOT NULL,
    column_name  VARCHAR(64) NOT NULL,
    column_label VARCHAR(64) DEFAULT NULL,
    data_type    VARCHAR(32) DEFAULT NULL,
    field_role   VARCHAR(16) DEFAULT NULL,
    format       VARCHAR(32) DEFAULT NULL,
    sort_no      INT         NOT NULL DEFAULT 0,
    deleted      TINYINT     NOT NULL DEFAULT 0
);

CREATE TABLE ds_dataset_param
(
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    dataset_id    BIGINT      NOT NULL,
    param_name    VARCHAR(64) NOT NULL,
    param_label   VARCHAR(64) DEFAULT NULL,
    param_type    VARCHAR(16) DEFAULT NULL,
    default_value VARCHAR(255) DEFAULT NULL,
    required      TINYINT     NOT NULL DEFAULT 0,
    sort_no       INT         NOT NULL DEFAULT 0,
    deleted       TINYINT     NOT NULL DEFAULT 0
);

-- P0 三期：可视化页面与组件（组件随页面整体重建）
CREATE TABLE viz_page
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(64)  NOT NULL,
    description VARCHAR(255) DEFAULT NULL,
    canvas_json TEXT,
    status      TINYINT      NOT NULL DEFAULT 1,
    version     INT          NOT NULL DEFAULT 0,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    create_by   VARCHAR(64)  DEFAULT NULL,
    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by   VARCHAR(64)  DEFAULT NULL,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE viz_component
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    page_id     BIGINT      NOT NULL,
    uid         VARCHAR(64) NOT NULL,
    comp_type   VARCHAR(16) NOT NULL,
    name        VARCHAR(64) DEFAULT NULL,
    x           INT         NOT NULL DEFAULT 0,
    y           INT         NOT NULL DEFAULT 0,
    w           INT         NOT NULL DEFAULT 0,
    h           INT         NOT NULL DEFAULT 0,
    z_index     INT         NOT NULL DEFAULT 0,
    props_json  TEXT,
    data_json   TEXT,
    sort_no     INT         NOT NULL DEFAULT 0,
    deleted     TINYINT     NOT NULL DEFAULT 0,
    create_by   VARCHAR(64) DEFAULT NULL,
    create_time TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by   VARCHAR(64) DEFAULT NULL,
    update_time TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- P0 四期：页面发布快照（版本）与分享链接
CREATE TABLE viz_page_version
(
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    page_id       BIGINT       NOT NULL,
    version_no    INT          NOT NULL,
    snapshot_json TEXT,
    remark        VARCHAR(255) DEFAULT NULL,
    published_by  BIGINT       DEFAULT NULL,
    published_at  TIMESTAMP    DEFAULT NULL,
    deleted       TINYINT      NOT NULL DEFAULT 0,
    create_by     VARCHAR(64)  DEFAULT NULL,
    create_time   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by     VARCHAR(64)  DEFAULT NULL,
    update_time   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_page_version UNIQUE (page_id, version_no)
);

CREATE TABLE viz_share
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    page_id     BIGINT       NOT NULL,
    version_id  BIGINT       NOT NULL,
    token       VARCHAR(64)  NOT NULL,
    access_mode VARCHAR(16)  NOT NULL DEFAULT 'PUBLIC',
    password    VARCHAR(128) DEFAULT NULL,
    expire_at   TIMESTAMP    DEFAULT NULL,
    enabled     TINYINT      NOT NULL DEFAULT 1,
    view_count  BIGINT       NOT NULL DEFAULT 0,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    create_by   VARCHAR(64)  DEFAULT NULL,
    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by   VARCHAR(64)  DEFAULT NULL,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_share_token UNIQUE (token)
);

CREATE INDEX idx_share_page ON viz_share (page_id);

-- P0 五期：登录日志、操作日志、字典、参数配置
CREATE TABLE sys_login_log
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    username   VARCHAR(64)  DEFAULT NULL,
    ip         VARCHAR(64)  DEFAULT NULL,
    user_agent VARCHAR(512) DEFAULT NULL,
    status     TINYINT      NOT NULL DEFAULT 0,
    message    VARCHAR(255) DEFAULT NULL,
    login_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_login_time ON sys_login_log (login_time);
CREATE INDEX idx_login_username ON sys_login_log (username);

CREATE TABLE sys_oper_log
(
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    title          VARCHAR(64)  DEFAULT NULL,
    business_type  VARCHAR(16)  DEFAULT NULL,
    method         VARCHAR(255) DEFAULT NULL,
    request_method VARCHAR(8)   DEFAULT NULL,
    request_uri    VARCHAR(255) DEFAULT NULL,
    oper_name      VARCHAR(64)  DEFAULT NULL,
    oper_ip        VARCHAR(64)  DEFAULT NULL,
    oper_param     TEXT,
    json_result    TEXT,
    status         TINYINT      NOT NULL DEFAULT 0,
    error_msg      VARCHAR(500) DEFAULT NULL,
    cost_ms        BIGINT       NOT NULL DEFAULT 0,
    oper_time      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_oper_time ON sys_oper_log (oper_time);
CREATE INDEX idx_oper_title ON sys_oper_log (title);

CREATE TABLE sys_dict_type
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    dict_name   VARCHAR(100) NOT NULL,
    dict_type   VARCHAR(100) NOT NULL,
    status      TINYINT      NOT NULL DEFAULT 1,
    remark      VARCHAR(255) DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    create_by   VARCHAR(64)  DEFAULT NULL,
    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by   VARCHAR(64)  DEFAULT NULL,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_dict_type UNIQUE (dict_type)
);

CREATE TABLE sys_dict_data
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    dict_type   VARCHAR(100) NOT NULL,
    dict_label  VARCHAR(100) NOT NULL,
    dict_value  VARCHAR(100) NOT NULL,
    dict_sort   INT          NOT NULL DEFAULT 0,
    tag_type    VARCHAR(16)  DEFAULT NULL,
    status      TINYINT      NOT NULL DEFAULT 1,
    remark      VARCHAR(255) DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    create_by   VARCHAR(64)  DEFAULT NULL,
    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by   VARCHAR(64)  DEFAULT NULL,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_dict_data_type ON sys_dict_data (dict_type);

CREATE TABLE sys_config
(
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    config_name  VARCHAR(100) NOT NULL,
    config_key   VARCHAR(100) NOT NULL,
    config_value VARCHAR(500) DEFAULT NULL,
    config_type  VARCHAR(16)  DEFAULT 'SYSTEM',
    remark       VARCHAR(255) DEFAULT NULL,
    deleted      TINYINT      NOT NULL DEFAULT 0,
    create_by    VARCHAR(64)  DEFAULT NULL,
    create_time  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by    VARCHAR(64)  DEFAULT NULL,
    update_time  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_config_key UNIQUE (config_key)
);

-- P1 模板市场：分类、模板、收藏
CREATE TABLE viz_template_category
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(64) NOT NULL,
    sort        INT         NOT NULL DEFAULT 0,
    status      TINYINT     NOT NULL DEFAULT 1,
    deleted     TINYINT     NOT NULL DEFAULT 0,
    create_by   VARCHAR(64) DEFAULT NULL,
    create_time TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by   VARCHAR(64) DEFAULT NULL,
    update_time TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_template_category_name UNIQUE (name)
);

CREATE TABLE viz_template
(
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    name           VARCHAR(128) NOT NULL,
    type           VARCHAR(16)  NOT NULL,
    category_id    BIGINT       DEFAULT NULL,
    description    VARCHAR(500) DEFAULT NULL,
    tags           VARCHAR(200) DEFAULT NULL,
    snapshot_json  TEXT,
    datasets_json  TEXT,
    source_page_id BIGINT       DEFAULT NULL,
    builtin        TINYINT      NOT NULL DEFAULT 0,
    status         TINYINT      NOT NULL DEFAULT 1,
    use_count      INT          NOT NULL DEFAULT 0,
    deleted        TINYINT      NOT NULL DEFAULT 0,
    create_by      VARCHAR(64)  DEFAULT NULL,
    create_time    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by      VARCHAR(64)  DEFAULT NULL,
    update_time    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_template_category ON viz_template (category_id);
CREATE INDEX idx_template_type_status ON viz_template (type, status);
CREATE INDEX idx_template_name ON viz_template (name);

CREATE TABLE viz_template_favorite
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_id BIGINT    NOT NULL,
    user_id     BIGINT    NOT NULL,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_template_user UNIQUE (template_id, user_id)
);

CREATE INDEX idx_template_favorite_user ON viz_template_favorite (user_id);

