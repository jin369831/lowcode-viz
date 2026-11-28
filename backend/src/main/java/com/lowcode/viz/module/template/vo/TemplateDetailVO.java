package com.lowcode.viz.module.template.vo;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 模板详情：元信息 + 快照 + 引用数据集清单 + 收藏状态。
 */
@Getter
@Setter
public class TemplateDetailVO {

    private Long id;
    private String name;
    private String type;
    private Long categoryId;
    private String categoryName;
    private String description;
    private String tags;
    private Integer builtin;
    private Integer status;
    private Integer useCount;
    private Boolean favorite;
    private Long favorites;
    private String createBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private JsonNode snapshot;
    private List<TemplateDatasetVO> datasets;
}
