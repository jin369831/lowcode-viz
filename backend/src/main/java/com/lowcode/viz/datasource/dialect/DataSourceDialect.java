package com.lowcode.viz.datasource.dialect;

/**
 * 数据源方言 SPI：一种数据库类型对应一个实现，由 {@link DialectRegistry} 统一注册与查找。
 * <p>新增数据库类型时只需实现本接口并注册为 Spring Bean，连接测试与数据源服务无需改动。</p>
 */
public interface DataSourceDialect {

    /** 类型编码，如 MYSQL、H2（大写，作为注册键） */
    String type();

    /** 展示名称 */
    String displayName();

    /** 拼接 JDBC URL */
    String buildUrl(DataSourceSpec spec);

    /** 默认用户名：用户名为空时使用；无默认值返回 null */
    String defaultUsername();

    /** 参数校验：不合法时抛 BusinessException（400） */
    void validate(DataSourceSpec spec);

    /** 默认主机：未填写时使用（H2 内存库为 localhost，MySQL 为 null 表示必填） */
    default String defaultHost() {
        return null;
    }

    /** 默认端口：未填写时使用（H2 内存库为 0，MySQL 为 null 表示必填） */
    default Integer defaultPort() {
        return null;
    }
}
