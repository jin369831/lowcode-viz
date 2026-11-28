package com.lowcode.viz.module.template.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 模板实例化请求：name 为空时使用模板名称。
 */
@Getter
@Setter
@Schema(description = "模板实例化请求")
public class TemplateInstantiateRequest {

    @Size(max = 64, message = "页面名称不能超过 64 个字符")
    private String name;
}
