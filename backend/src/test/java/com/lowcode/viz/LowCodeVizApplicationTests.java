package com.lowcode.viz;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 上下文加载测试：确保所有配置、Mapper、Security 链可正常装配。
 */
@SpringBootTest
@ActiveProfiles("test")
class LowCodeVizApplicationTests {

    @Test
    void contextLoads() {
    }
}
