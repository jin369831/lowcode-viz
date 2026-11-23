package com.lowcode.viz.datasource.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 临时连接测试请求体（不落库）。
 */
@Getter
@Setter
@Schema(description = "数据源连接测试请求")
public class DataSourceTestRequest {

    @Schema(description = "类型，当前仅支持 MYSQL", example = "MYSQL")
    private String type;

    @NotBlank(message = "主机不能为空")
    private String host;

    @NotNull(message = "端口不能为空")
    @Min(value = 1, message = "端口范围 1-65535")
    @Max(value = 65535, message = "端口范围 1-65535")
    private Integer port;

    @NotBlank(message = "数据库名不能为空")
    private String databaseName;

    @NotBlank(message = "用户名不能为空")
    private String username;

    @Schema(description = "密码")
    private String password;
}
