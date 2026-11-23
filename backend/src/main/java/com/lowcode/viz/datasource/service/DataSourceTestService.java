package com.lowcode.viz.datasource.service;

import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.datasource.dto.DataSourceTestRequest;
import com.lowcode.viz.datasource.vo.DataSourceTestVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;

/**
 * 数据源连接测试服务：使用 JDBC 动态连接目标数据库并读取产品信息。
 * <p>安全约束：任何日志都不得输出密码。</p>
 */
@Slf4j
@Service
public class DataSourceTestService {

    /** 连接超时（秒） */
    private static final int LOGIN_TIMEOUT_SECONDS = 5;

    /**
     * 测试数据库连通性。
     *
     * @throws BusinessException URL 非法或连接失败（HTTP 400）
     */
    public DataSourceTestVO testConnection(DataSourceTestRequest request) {
        String url = request.getUrl();
        if (!StringUtils.hasText(url) || !url.startsWith("jdbc:")) {
            throw new BusinessException("JDBC URL 非法，必须以 jdbc: 开头");
        }
        String driverClassName = request.getDriverClassName();
        try {
            // 可选：显式加载驱动；不传时由 DriverManager 依据 URL 自动选择
            if (StringUtils.hasText(driverClassName)) {
                Class.forName(driverClassName);
            }
            // 全局登录超时，避免目标库不可达时请求长时间挂起
            DriverManager.setLoginTimeout(LOGIN_TIMEOUT_SECONDS);
            try (Connection connection = DriverManager.getConnection(
                    url, request.getUsername(), request.getPassword())) {
                DatabaseMetaData metaData = connection.getMetaData();
                String productName = metaData.getDatabaseProductName();
                String productVersion = metaData.getDatabaseProductVersion();
                log.info("数据源连接测试成功: url={}, product={} {}", url, productName, productVersion);
                return new DataSourceTestVO(true, productName, productVersion, "连接成功");
            }
        } catch (Exception e) {
            // 仅记录 URL 与异常摘要，绝不能记录用户名/密码
            log.warn("数据源连接测试失败: url={}, error={}", url, e.getMessage());
            throw new BusinessException("数据库连接失败：" + e.getMessage());
        }
    }
}
