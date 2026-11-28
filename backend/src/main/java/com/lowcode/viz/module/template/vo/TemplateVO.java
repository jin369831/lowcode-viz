package com.lowcode.viz.module.template.vo;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 模板分页列表项。
 *
 * <p>市场卡片需要用 {@code PageRenderer} 渲染缩略图，因此列表同样返回
 * {@code snapshot} 与 {@code datasets}（单个模板 1–3KB，分页 12 条可控）。</p>
 */
@Getter
@Setter
public class TemplateVO {

    private Long id;
    private String name;
    private String type;
    private Long categoryId;
    private String categoryName;
    private String description;
    private String tags;
    /** 与发布快照同构的页面快照（供卡片缩略渲染） */
    private JsonNode snapshot;
    /** 快照引用的数据集（名称 + 数据源类型），用于前端预取预览数据 */
    private List<TemplateDatasetVO> datasets;
    private Integer builtin;
    private Integer status;
    private Integer useCount;
    private Boolean favorite;
    private String createBy;
    private LocalDateTime createTime;
}
