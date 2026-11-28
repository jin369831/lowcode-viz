package com.lowcode.viz.module.template.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 模板分类新增/修改请求。
 */
@Getter
@Setter
@Schema(description = "模板分类保存请求")
public class TemplateCategorySaveRequest {

    @NotBlank(message = "分类名称不能为空")
    @Size(max = 64, message = "分类名称不能超过 64 个字符")
    private String name;

    @Schema(description = "排序值，越小越靠前")
    private Integer sort;

    @Schema(description = "状态：1-启用，0-停用")
    private Integer status;
}
