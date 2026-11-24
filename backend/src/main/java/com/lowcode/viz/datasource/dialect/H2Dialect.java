package com.lowcode.viz.datasource.dialect;

import com.lowcode.viz.common.BusinessException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * H2 方言：内存库（演示与测试用），进程退出即销毁。
 * <p>不需要主机与端口；用户名为空时使用默认的 sa。</p>
 */
@Component
public class H2Dialect implements DataSourceDialect {

    public static final String TYPE = "H2";

    private static final String DEFAULT_USERNAME = "sa";

    private static final String DEFAULT_HOST = "localhost";

    private static final int DEFAULT_PORT = 0;

    private static final String URL_TEMPLATE = "jdbc:h2:mem:%s;MODE=MySQL;DB_CLOSE_DELAY=-1";

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public String displayName() {
        return "H2 内存库";
    }

    @Override
    public String buildUrl(DataSourceSpec spec) {
        return String.format(URL_TEMPLATE, spec.databaseName());
    }

    @Override
    public String defaultUsername() {
        return DEFAULT_USERNAME;
    }

    @Override
    public String defaultHost() {
        return DEFAULT_HOST;
    }

    @Override
    public Integer defaultPort() {
        return DEFAULT_PORT;
    }

    @Override
    public void validate(DataSourceSpec spec) {
        if (!StringUtils.hasText(spec.databaseName())) {
            throw new BusinessException("数据库名不能为空");
        }
    }
}
