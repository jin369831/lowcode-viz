package com.lowcode.viz.module.page.vo;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * 页面组件视图：与契约字段逐字一致（不含数据库主键与删改审计字段）。
 */
@Getter
@Setter
@Schema(description = "页面组件")
public class PageComponentVO {

    private String uid;

    private String compType;

    private String name;

    private Integer x;

    private Integer y;

    private Integer w;

    private Integer h;

    private Integer zIndex;

    @Schema(description = "样式与展示配置")
    private JsonNode props;

    @Schema(description = "数据绑定")
    private JsonNode data;
}
