package com.lowcode.viz.module.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 新增角色请求体。
 */
@Getter
@Setter
@Schema(description = "新增角色请求")
public class RoleCreateRequest {

    @NotBlank(message = "角色编码不能为空")
    @Size(max = 64, message = "角色编码长度不能超过 64")
    @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]*$", message = "角色编码只能包含字母、数字和下划线，且以字母开头")
    @Schema(description = "角色编码，如 DESIGNER")
    private String code;

    @NotBlank(message = "角色名称不能为空")
    @Size(max = 64, message = "角色名称长度不能超过 64")
    private String name;

    @Size(max = 255, message = "描述长度不能超过 255")
    private String description;
}
