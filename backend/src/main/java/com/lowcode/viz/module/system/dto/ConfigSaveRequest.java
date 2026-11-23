package com.lowcode.viz.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 参数配置新增/修改请求。
 */
@Getter
@Setter
public class ConfigSaveRequest {

    @NotBlank(message = "参数名称不能为空")
    @Size(max = 100, message = "参数名称长度不能超过 100")
    private String configName;

    @NotBlank(message = "参数键名不能为空")
    @Size(max = 100, message = "参数键名长度不能超过 100")
    @Pattern(regexp = "^[A-Za-z0-9_.]+$", message = "参数键名只能包含字母、数字、下划线与点")
    private String configKey;

    @NotBlank(message = "参数键值不能为空")
    @Size(max = 500, message = "参数键值长度不能超过 500")
    private String configValue;

    /** SYSTEM / BIZ，默认 SYSTEM */
    @Pattern(regexp = "^(SYSTEM|BIZ)?$", message = "参数类型只能为 SYSTEM 或 BIZ")
    private String configType;

    @Size(max = 255, message = "备注长度不能超过 255")
    private String remark;
}
