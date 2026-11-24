package com.lowcode.viz.module.page.vo;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 页面详情视图：页面基础信息 + 画布配置 + 全部组件。
 */
@Getter
@Setter
@Schema(description = "页面详情")
public class PageDetailVO {

    private Long id;

    private String name;

    private String description;

    @Schema(description = "状态：1-启用，0-停用")
    private Integer status;

    @Schema(description = "设计稿配置")
    private JsonNode canvas;

    @Schema(description = "乐观锁版本号")
    private Integer version;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private List<PageComponentVO> components;
}
