package com.lowcode.viz.module.template.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 从页面创建模板请求。componentUid 为空时整页保存，非空时只保存该组件。
 */
@Getter
@Setter
@Schema(description = "从页面创建模板请求")
public class TemplateFromPageRequest {

    @Size(max = 128, message = "模板名称不能超过 128 个字符")
    private String name;

    private Long categoryId;

    @Size(max = 500, message = "模板描述不能超过 500 个字符")
    private String description;

    @Size(max = 200, message = "标签不能超过 200 个字符")
    private String tags;

    @Schema(description = "组件 uid；为空表示整页模板，非空表示单组件模板")
    private String componentUid;
}
