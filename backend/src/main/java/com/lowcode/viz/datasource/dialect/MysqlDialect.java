package com.lowcode.viz.datasource.dialect;

import com.lowcode.viz.common.BusinessException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * MySQL 方言：主机与端口必填，URL 带 UTF-8、时区与 5 秒连接超时。
 */
@Component
public class MysqlDialect implements DataSourceDialect {

    public static final String TYPE = "MYSQL";

    /** 连接超时（毫秒），与连接测试器的登录超时保持一致 */
    private static final int CONNECT_TIMEOUT_MILLIS = 5000;

    private static final String URL_TEMPLATE =
            "jdbc:mysql://%s:%d/%s?useSSL=false&characterEncoding=utf8"
                    + "&serverTimezone=Asia/Shanghai&connectTimeout=%d";

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public String displayName() {
        return "MySQL";
    }

    @Override
    public String buildUrl(DataSourceSpec spec) {
        return String.format(URL_TEMPLATE, spec.host(), spec.port(), spec.databaseName(), CONNECT_TIMEOUT_MILLIS);
    }

    @Override
    public String defaultUsername() {
        return null;
    }

    @Override
    public void validate(DataSourceSpec spec) {
        if (!StringUtils.hasText(spec.host())) {
            throw new BusinessException("MySQL 数据源必须填写主机地址");
        }
        if (spec.port() == null || spec.port() < 1 || spec.port() > 65535) {
            throw new BusinessException("MySQL 数据源端口必须在 1-65535 之间");
        }
        if (!StringUtils.hasText(spec.databaseName())) {
            throw new BusinessException("数据库名不能为空");
        }
        if (!StringUtils.hasText(spec.username())) {
            throw new BusinessException("用户名不能为空");
        }
    }
}
