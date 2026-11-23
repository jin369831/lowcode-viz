package com.lowcode.viz.module.share.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/**
 * 查看端校验分享密码请求。
 */
@Getter
@Setter
@Schema(description = "校验分享密码请求")
public class ViewPasswordRequest {

    @NotBlank(message = "访问密码不能为空")
    private String password;
}
