package com.lowcode.viz.module.template.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 模板元信息修改请求：只允许改名称、分类、描述、标签、上下架状态。
 */
@Getter
@Setter
@Schema(description = "模板元信息修改请求")
public class TemplateUpdateRequest {

    @Size(max = 128, message = "模板名称不能超过 128 个字符")
    private String name;

    private Long categoryId;

    @Size(max = 500, message = "模板描述不能超过 500 个字符")
    private String description;

    @Size(max = 200, message = "标签不能超过 200 个字符")
    private String tags;

    @Schema(description = "状态：1-上架，0-下架")
    private Integer status;
}
