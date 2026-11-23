package com.lowcode.viz.module.share.vo;

import com.fasterxml.jackson.databind.JsonNode;
import com.lowcode.viz.module.page.vo.PageComponentVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 查看端页面渲染数据（契约 §4）。
 * <p>PASSWORD 模式且未提供有效票据时 needPassword=true 且 components 为空，不计数。
 * 同时提供 page 对象与扁平的 pageName / canvas，兼容契约与任务描述两种字段约定。</p>
 */
@Getter
@Setter
@Schema(description = "查看端页面数据")
public class ViewVO {

    private ViewPageVO page;

    @Schema(description = "页面名称（兼容扁平字段）")
    private String pageName;

    @Schema(description = "画布配置（兼容扁平字段）")
    private JsonNode canvas;

    private List<PageComponentVO> components;

    @Schema(description = "快照版本号")
    private Integer snapshotVersion;

    private LocalDateTime publishedAt;

    @Schema(description = "是否需要访问密码")
    private Boolean needPassword;

    private LocalDateTime expireAt;
}
