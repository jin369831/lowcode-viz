package com.lowcode.viz.datasource.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据源连接测试请求体。
 */
@Getter
@Setter
public class DataSourceTestRequest {

    /** JDBC URL，必须以 jdbc: 开头，如 jdbc:mysql://localhost:3306/demo */
    @NotBlank(message = "JDBC URL 不能为空")
    private String url;

    private String username;

    private String password;

    /** 可选：驱动类名，如 com.mysql.cj.jdbc.Driver；不传则由 DriverManager 自动匹配 */
    private String driverClassName;
}
