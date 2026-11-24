package com.lowcode.viz.module.page.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 仅保存组件列表的请求体（整页替换式）。
 */
@Getter
@Setter
@Schema(description = "页面组件列表保存请求")
public class PageComponentsRequest {

    @NotNull(message = "组件列表不能为空")
    @Valid
    private List<PageComponentRequest> components;

    @Schema(description = "乐观锁版本号：传入则校验并发修改，为空不校验")
    private Integer version;
}
