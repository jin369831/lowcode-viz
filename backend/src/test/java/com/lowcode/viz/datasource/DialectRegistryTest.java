package com.lowcode.viz.datasource;

import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.datasource.dialect.DataSourceDialect;
import com.lowcode.viz.datasource.dialect.DataSourceSpec;
import com.lowcode.viz.datasource.dialect.DialectRegistry;
import com.lowcode.viz.datasource.dialect.H2Dialect;
import com.lowcode.viz.datasource.dialect.MysqlDialect;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 数据源方言注册表单元测试：验证类型注册、默认值与未知类型提示。
 */
class DialectRegistryTest {

    private final DialectRegistry registry = new DialectRegistry(List.of(new MysqlDialect(), new H2Dialect()));

    @Test
    @DisplayName("支持的类型按名称排序，包含 MYSQL 与 H2")
    void supportedTypes_containsMysqlAndH2() {
        assertThat(registry.supportedTypes()).containsExactly("H2", "MYSQL");
    }

    @Test
    @DisplayName("H2 方言提供默认用户名 sa 与内存库 URL 模板")
    void h2Dialect_hasDefaults() {
        DataSourceDialect dialect = registry.require("H2");
        assertThat(dialect.type()).isEqualTo("H2");
        assertThat(dialect.defaultUsername()).isEqualTo("sa");
        assertThat(dialect.defaultHost()).isEqualTo("localhost");
        assertThat(dialect.defaultPort()).isZero();
        assertThat(dialect.buildUrl(new DataSourceSpec("localhost", 0, "demo", "sa", "")))
                .isEqualTo("jdbc:h2:mem:demo;MODE=MySQL;DB_CLOSE_DELAY=-1");
        dialect.validate(new DataSourceSpec("localhost", 0, "demo", "sa", ""));
    }

    @Test
    @DisplayName("MySQL 方言要求主机与合法端口")
    void mysqlDialect_validatesAddress() {
        MysqlDialect dialect = new MysqlDialect();
        assertThatThrownBy(() -> dialect.validate(new DataSourceSpec(null, 3306, "demo", "root", "root")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("主机地址");
        assertThatThrownBy(() -> dialect.validate(new DataSourceSpec("localhost", 0, "demo", "root", "root")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("端口必须在 1-65535");
        assertThatThrownBy(() -> dialect.validate(new DataSourceSpec("localhost", 3306, "demo", "", "root")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("用户名不能为空");
    }

    @Test
    @DisplayName("未注册类型提示支持列表，类型为空时回退 MYSQL")
    void require_unknownType_throwsWithSupportedList() {
        assertThatThrownBy(() -> registry.require("ORACLE"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不支持的数据源类型：ORACLE")
                .hasMessageContaining("支持：MYSQL、H2");
        assertThat(registry.require(null).type()).isEqualTo("MYSQL");
        assertThat(registry.require("mysql").type()).isEqualTo("MYSQL");
    }

    @Test
    @DisplayName("H2 方言缺少数据库名时拒绝")
    void h2Dialect_requiresDatabaseName() {
        assertThatThrownBy(() -> new H2Dialect().validate(new DataSourceSpec(null, null, " ", "sa", "")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("数据库名不能为空");
    }
}
