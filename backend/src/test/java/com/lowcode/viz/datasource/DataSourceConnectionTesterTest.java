package com.lowcode.viz.datasource;

import com.lowcode.viz.datasource.service.DataSourceConnectionTester;
import com.lowcode.viz.datasource.vo.DataSourceTestVO;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 连接测试器单元测试：不依赖 Spring 容器，直接使用 H2 / 不可达地址。
 */
class DataSourceConnectionTesterTest {

    private final DataSourceConnectionTester tester = new DataSourceConnectionTester();

    /** 拼接的 MySQL URL 必须带超时与时区参数 */
    @Test
    void buildMysqlUrl_containsRequiredParams() {
        String url = tester.buildMysqlUrl("127.0.0.1", 3306, "demo");
        assertThat(url).startsWith("jdbc:mysql://127.0.0.1:3306/demo")
                .contains("useSSL=false")
                .contains("characterEncoding=utf8")
                .contains("serverTimezone=Asia/Shanghai")
                .contains("connectTimeout=5000");
    }

    /** H2 内存库连接成功 */
    @Test
    void testByUrl_h2_returnsSuccess() {
        DataSourceTestVO result = tester.testByUrl(
                "jdbc:h2:mem:ds_test_conn;DB_CLOSE_DELAY=-1", "sa", "");
        assertThat(result.getSuccess()).isTrue();
        assertThat(result.getProductName()).containsIgnoringCase("H2");
        assertThat(result.getMessage()).isEqualTo("连接成功");
        assertThat(result.getLatencyMs()).isGreaterThanOrEqualTo(0L);
    }

    /** 不可达地址：失败但返回友好提示，不抛异常 */
    @Test
    void testByUrl_unreachable_returnsFriendlyFailure() {
        DataSourceTestVO result = tester.testByUrl(
                "jdbc:mysql://127.0.0.1:1/not_exists?connectTimeout=2000", "nobody", "nopwd");
        assertThat(result.getSuccess()).isFalse();
        assertThat(result.getMessage()).isNotBlank();
        assertThat(result.getProductName()).isNull();
    }
}
