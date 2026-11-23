package com.lowcode.viz.module.page.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 页面组件保存请求（不含 id，由后端重建）。
 */
@Getter
@Setter
@Schema(description = "页面组件保存请求")
public class PageComponentRequest {

    @NotBlank(message = "组件 uid 不能为空")
    @Size(max = 64, message = "组件 uid 长度不能超过 64")
    private String uid;

    @NotBlank(message = "组件类型不能为空")
    @Size(max = 16, message = "组件类型长度不能超过 16")
    @Schema(description = "BAR/LINE/PIE/TABLE/TEXT/IMAGE/STAT")
    private String compType;

    @Size(max = 64, message = "组件名称长度不能超过 64")
    private String name;

    @NotNull(message = "组件坐标 x 不能为空")
    @Min(value = 0, message = "组件坐标与尺寸必须为非负数")
    private Integer x;

    @NotNull(message = "组件坐标 y 不能为空")
    @Min(value = 0, message = "组件坐标与尺寸必须为非负数")
    private Integer y;

    @NotNull(message = "组件宽度 w 不能为空")
    @Min(value = 0, message = "组件坐标与尺寸必须为非负数")
    private Integer w;

    @NotNull(message = "组件高度 h 不能为空")
    @Min(value = 0, message = "组件坐标与尺寸必须为非负数")
    private Integer h;

    private Integer zIndex;

    @Schema(description = "样式与展示配置，后端透传")
    private JsonNode props;

    @Schema(description = "数据绑定，后端透传")
    private JsonNode data;

    private Integer sortNo;
}
