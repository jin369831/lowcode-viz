package com.lowcode.viz.datasource;

import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.datasource.dto.DataSourceTestRequest;
import com.lowcode.viz.datasource.service.DataSourceTestService;
import com.lowcode.viz.datasource.vo.DataSourceTestVO;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 数据源连接测试单元测试：使用 H2 内存库验证动态 JDBC 连接。
 */
class DataSourceTestServiceTest {

    private final DataSourceTestService dataSourceTestService = new DataSourceTestService();

    @Test
    void testConnection_withH2_success() {
        DataSourceTestRequest request = new DataSourceTestRequest();
        request.setUrl("jdbc:h2:mem:ds_test;DB_CLOSE_DELAY=-1");
        request.setUsername("sa");
        request.setPassword("");

        DataSourceTestVO result = dataSourceTestService.testConnection(request);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getProductName()).containsIgnoringCase("H2");
        assertThat(result.getProductVersion()).isNotBlank();
        assertThat(result.getMessage()).isEqualTo("连接成功");
    }

    @Test
    void testConnection_withNonJdbcUrl_throwsBusinessException() {
        DataSourceTestRequest request = new DataSourceTestRequest();
        request.setUrl("mysql://localhost:3306/demo");
        request.setUsername("root");
        request.setPassword("root");

        assertThatThrownBy(() -> dataSourceTestService.testConnection(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("jdbc:");
    }

    @Test
    void testConnection_withUnknownDriver_throwsBusinessException() {
        DataSourceTestRequest request = new DataSourceTestRequest();
        request.setUrl("jdbc:h2:mem:ds_test_2");
        request.setUsername("sa");
        request.setPassword("");
        request.setDriverClassName("com.example.NoSuchDriver");

        assertThatThrownBy(() -> dataSourceTestService.testConnection(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("数据库连接失败");
    }
}
