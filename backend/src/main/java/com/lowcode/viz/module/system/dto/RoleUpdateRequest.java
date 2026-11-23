package com.lowcode.viz.module.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 编辑角色请求体（不含 code：内置角色编码不可修改）。
 */
@Getter
@Setter
@Schema(description = "编辑角色请求")
public class RoleUpdateRequest {

    @NotBlank(message = "角色名称不能为空")
    @Size(max = 64, message = "角色名称长度不能超过 64")
    private String name;

    @Size(max = 255, message = "描述长度不能超过 255")
    private String description;

    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;
}
