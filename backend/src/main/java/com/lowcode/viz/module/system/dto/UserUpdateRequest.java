package com.lowcode.viz.module.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 编辑用户请求体（不含 username、password）。
 */
@Getter
@Setter
@Schema(description = "编辑用户请求")
public class UserUpdateRequest {

    @Size(max = 64, message = "昵称长度不能超过 64")
    private String nickname;

    @Email(message = "邮箱格式不正确")
    @Size(max = 128, message = "邮箱长度不能超过 128")
    private String email;

    @Size(max = 32, message = "手机号长度不能超过 32")
    private String phone;

    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;

    @Schema(description = "角色 id 列表")
    private List<Long> roleIds;
}
