package com.lowcode.viz.datasource.dialect;

/**
 * 数据源连接参数值对象。
 * <p>由 Service 层从请求或数据库实体组装，方言实现只负责校验与拼装 URL，不再感知请求 DTO。</p>
 *
 * @param host         主机地址（H2 内存库可为空）
 * @param port         端口（H2 内存库可为空）
 * @param databaseName 数据库名
 * @param username     用户名（可空，方言可给出默认值）
 * @param password     密码（仅用于建连，禁止打印）
 */
public record DataSourceSpec(String host, Integer port, String databaseName, String username, String password) {
}
