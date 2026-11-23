package com.lowcode.viz.datasource.service;

import com.lowcode.viz.datasource.vo.DataSourceTestVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * 数据源连接测试器：直接使用 {@link DriverManager} 建立一次性连接，不进入连接池。
 * <p>安全与体验要求：</p>
 * <ul>
 *     <li>登录超时固定 5 秒，避免请求长时间挂起</li>
 *     <li>连接失败不抛异常，返回 success=false 与友好提示</li>
 *     <li>日志只记录地址与错误摘要，绝不打印密码</li>
 * </ul>
 */
@Slf4j
@Component
public class DataSourceConnectionTester {

    /** 连接超时（秒） */
    public static final int LOGIN_TIMEOUT_SECONDS = 5;

    /** 支持的数据库类型 */
    public static final String TYPE_MYSQL = "MYSQL";

    public static final String TYPE_H2 = "H2";

    private static final String MYSQL_URL_TEMPLATE =
            "jdbc:mysql://%s:%d/%s?useSSL=false&characterEncoding=utf8"
                    + "&serverTimezone=Asia/Shanghai&connectTimeout=%d";

    private static final String H2_URL_TEMPLATE = "jdbc:h2:mem:%s;MODE=MySQL;DB_CLOSE_DELAY=-1";

    /**
     * 拼接 MySQL JDBC URL（仅支持 MYSQL，类型校验在 Service 层完成）。
     */
    public String buildMysqlUrl(String host, Integer port, String databaseName) {
        return String.format(MYSQL_URL_TEMPLATE, host, port, databaseName, LOGIN_TIMEOUT_SECONDS * 1000);
    }

    /**
     * 拼接 H2 内存库 JDBC URL（演示/测试用，进程退出即销毁）。
     */
    public String buildH2Url(String databaseName) {
        return String.format(H2_URL_TEMPLATE, databaseName);
    }

    /**
     * 按数据源类型拼接 JDBC URL。
     */
    public String buildUrl(String type, String host, Integer port, String databaseName) {
        return TYPE_H2.equalsIgnoreCase(type)
                ? buildH2Url(databaseName)
                : buildMysqlUrl(host, port, databaseName);
    }

    /**
     * 按主机/端口/库名测试 MySQL 连接。
     */
    public DataSourceTestVO testMysql(String host, Integer port, String databaseName,
                                      String username, String password) {
        return testByUrl(buildMysqlUrl(host, port, databaseName), username, password);
    }

    /**
     * 按库名测试 H2 内存库连接（仅演示/测试用）。
     * <p>H2 不区分用户，用户名留空时使用默认的 sa，避免空用户名建连失败。</p>
     */
    public DataSourceTestVO testH2(String databaseName, String username, String password) {
        String user = (username == null || username.isBlank()) ? "sa" : username.trim();
        return testByUrl(buildH2Url(databaseName), user, password == null ? "" : password);
    }

    /**
     * 按数据源类型测试连接。
     */
    public DataSourceTestVO testByType(String type, String host, Integer port, String databaseName,
                                       String username, String password) {
        return testByUrl(buildUrl(type, host, port, databaseName), username, password);
    }

    /**
     * 按完整 JDBC URL 测试连接（便于扩展其他数据库、便于测试）。
     *
     * @param jdbcUrl  JDBC URL
     * @param username 用户名
     * @param password 密码（仅用于建连，不写日志）
     */
    public DataSourceTestVO testByUrl(String jdbcUrl, String username, String password) {
        long start = System.currentTimeMillis();
        try {
            DriverManager.setLoginTimeout(LOGIN_TIMEOUT_SECONDS);
            try (Connection connection = DriverManager.getConnection(jdbcUrl, username, password)) {
                DatabaseMetaData metaData = connection.getMetaData();
                return new DataSourceTestVO(true, "连接成功",
                        metaData.getDatabaseProductName(), metaData.getDatabaseProductVersion(),
                        System.currentTimeMillis() - start);
            }
        } catch (SQLException e) {
            // 只记录地址与错误摘要，禁止输出密码
            log.warn("数据源连接测试失败: url={}, error={}", jdbcUrl, e.getMessage());
            return new DataSourceTestVO(false, friendlyMessage(e), null, null,
                    System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.warn("数据源连接测试异常: url={}, error={}", jdbcUrl, e.getMessage());
            return new DataSourceTestVO(false, "连接失败：" + e.getMessage(), null, null,
                    System.currentTimeMillis() - start);
        }
    }

    /** 将底层异常转换为前端可直接展示的中文提示 */
    public String friendlyMessage(SQLException e) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        String lower = message.toLowerCase();
        if (hasCause(e, UnknownHostException.class)) {
            return "主机不可达，请检查主机地址是否正确";
        }
        if (hasCause(e, ConnectException.class) || lower.contains("connection refused")) {
            return "无法连接到数据库，请检查主机与端口";
        }
        if (e instanceof java.sql.SQLTimeoutException
                || hasCause(e, SocketTimeoutException.class)
                || lower.contains("timeout")
                || lower.contains("timed out")) {
            return "连接超时（5 秒），请检查网络与数据库服务状态";
        }
        if (lower.contains("access denied")) {
            return "认证失败：用户名或密码错误";
        }
        if (lower.contains("unknown database")) {
            return "数据库不存在，请检查数据库名";
        }
        if (lower.contains("communications link failure")) {
            return "无法连接到数据库，请检查主机与端口";
        }
        return "连接失败：" + message;
    }

    private boolean hasCause(Throwable throwable, Class<? extends Throwable> type) {
        Throwable cause = throwable;
        while (cause != null) {
            if (type.isInstance(cause)) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }
}
