package com.lowcode.viz;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 低代码可视化平台后端启动类
 */
@SpringBootApplication
@MapperScan("com.lowcode.viz.**.mapper")
public class LowCodeVizApplication {

    public static void main(String[] args) {
        SpringApplication.run(LowCodeVizApplication.class, args);
    }
}
