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

    @Schema(description = "类型，支持 MYSQL / H2（H2 为内存库，仅演示测试用）", example = "MYSQL")
    private String type;

    @Schema(description = "主机；H2 类型可留空")
    private String host;

    @Schema(description = "端口；H2 类型可留空")
    @Min(value = 0, message = "端口范围 0-65535")
    @Max(value = 65535, message = "端口范围 0-65535")
    private Integer port;

    @NotBlank(message = "数据库名不能为空")
    private String databaseName;

    @Schema(description = "用户名；H2 类型可留空（默认 sa）")
    private String username;

    @Schema(description = "密码")
    private String password;
}
