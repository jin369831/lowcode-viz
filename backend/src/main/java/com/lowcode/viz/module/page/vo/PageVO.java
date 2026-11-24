package com.lowcode.viz.module.page.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 页面列表项：不含组件明细，仅给出组件数量（列表展示用）。
 */
@Getter
@Setter
@Schema(description = "页面列表项")
public class PageVO {

    private Long id;

    private String name;

    private String description;

    @Schema(description = "状态：1-启用，0-停用")
    private Integer status;

    @Schema(description = "组件数量")
    private Integer componentCount;

    @Schema(description = "乐观锁版本号")
    private Integer version;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
