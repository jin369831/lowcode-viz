package com.lowcode.viz.module.page.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 页面保存请求：新建与整体保存共用。
 * <p>components 为 null 时表示不修改组件（兼容仅改基础信息的调用）；非 null 时整体替换。</p>
 */
@Getter
@Setter
@Schema(description = "页面保存请求")
public class PageSaveRequest {

    @NotBlank(message = "页面名称不能为空")
    @Size(max = 64, message = "页面名称长度不能超过 64")
    private String name;

    @Size(max = 255, message = "备注长度不能超过 255")
    private String description;

    @Schema(description = "设计稿配置：{\"width\":1920,\"height\":1080,\"background\":\"#0b1a33\"}")
    private JsonNode canvas;

    @Schema(description = "状态：1-启用，0-停用")
    private Integer status;

    @Schema(description = "乐观锁版本号：传入则校验并发修改，为空不校验（兼容旧前端）")
    private Integer version;

    @Valid
    @Schema(description = "组件列表（不含 id，后端按 uid 整体重建）")
    private List<PageComponentRequest> components;
}
