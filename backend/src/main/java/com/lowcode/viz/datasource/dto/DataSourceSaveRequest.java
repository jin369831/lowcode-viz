package com.lowcode.viz.datasource.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 新增/编辑数据源请求体。
 * <p>编辑时 password 为空表示不修改原密码。</p>
 */
@Getter
@Setter
@Schema(description = "数据源保存请求")
public class DataSourceSaveRequest {

    @NotBlank(message = "数据源名称不能为空")
    @Size(max = 64, message = "数据源名称长度不能超过 64")
    private String name;

    @Schema(description = "类型，支持 MYSQL / H2（H2 为内存库，仅演示测试用）", example = "MYSQL")
    private String type;

    @Schema(description = "主机；H2 类型可留空")
    @Size(max = 128, message = "主机长度不能超过 128")
    private String host;

    @Schema(description = "端口；H2 类型可留空")
    @Min(value = 0, message = "端口范围 0-65535")
    @Max(value = 65535, message = "端口范围 0-65535")
    private Integer port;

    @NotBlank(message = "数据库名不能为空")
    @Size(max = 128, message = "数据库名长度不能超过 128")
    private String databaseName;

    @Schema(description = "用户名；H2 类型可留空")
    @Size(max = 128, message = "用户名长度不能超过 128")
    private String username;

    @Schema(description = "密码；编辑时留空表示不修改")
    private String password;

    @Min(value = 1, message = "连接池上限至少为 1")
    @Max(value = 100, message = "连接池上限不能超过 100")
    private Integer poolMax;

    @Min(value = 1, message = "连接池超时至少为 1 秒")
    @Max(value = 600, message = "连接池超时不能超过 600 秒")
    private Integer poolTimeout;

    @Size(max = 255, message = "备注长度不能超过 255")
    private String remark;
}
