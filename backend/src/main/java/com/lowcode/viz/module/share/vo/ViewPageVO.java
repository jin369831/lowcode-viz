package com.lowcode.viz.module.share.vo;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * 查看端页面基本信息（来自发布快照，不暴露后台编辑字段）。
 */
@Getter
@Setter
@Schema(description = "查看端页面信息")
public class ViewPageVO {

    private Long id;

    private String name;

    private String description;

    @Schema(description = "画布配置")
    private JsonNode canvasJson;
}
