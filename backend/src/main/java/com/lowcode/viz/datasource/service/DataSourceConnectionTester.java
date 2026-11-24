package com.lowcode.viz.datasource.service;

import com.lowcode.viz.datasource.dialect.DataSourceDialect;
import com.lowcode.viz.datasource.dialect.DataSourceSpec;
import com.lowcode.viz.datasource.dialect.DialectRegistry;
import com.lowcode.viz.datasource.vo.DataSourceTestVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * 数据源连接测试器：直接使用 {@link DriverManager} 建立一次性连接，不进入连接池。
 * <p>URL 拼装与参数校验全部委托给 {@link DialectRegistry} 中的方言实现，本类不再关心具体数据库类型。</p>
 * <p>安全与体验要求：</p>
 * <ul>
 *     <li>登录超时固定 5 秒，避免请求长时间挂起</li>
 *     <li>连接失败不抛异常，返回 success=false 与友好提示</li>
 *     <li>日志只记录地址与错误摘要，绝不打印密码</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSourceConnectionTester {

    /** 连接超时（秒） */
    public static final int LOGIN_TIMEOUT_SECONDS = 5;

    private final DialectRegistry dialectRegistry;

    /**
     * 按数据源类型拼接 JDBC URL。
     */
    public String buildUrl(String type, DataSourceSpec spec) {
        return dialectRegistry.require(type).buildUrl(spec);
    }

    /**
     * 按类型测试连接：先由方言校验参数并拼装 URL，再建立一次性连接。
     * <p>用户名为空时使用方言默认用户名（如 H2 的 sa）。</p>
     */
    public DataSourceTestVO test(String type, DataSourceSpec spec) {
        DataSourceDialect dialect = dialectRegistry.require(type);
        dialect.validate(spec);
        String username = StringUtils.hasText(spec.username()) ? spec.username().trim() : dialect.defaultUsername();
        String password = spec.password() == null ? "" : spec.password();
        return testByUrl(dialect.buildUrl(spec), username, password);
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
