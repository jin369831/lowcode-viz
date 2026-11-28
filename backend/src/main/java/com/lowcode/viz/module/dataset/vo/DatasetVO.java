package com.lowcode.viz.module.dataset.vo;

import com.lowcode.viz.module.dataset.dto.FilterRuleRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 数据集视图对象：列表与详情共用。
 */
@Getter
@Setter
@Schema(description = "数据集信息")
public class DatasetVO {

    private Long id;

    private String name;

    private Long datasourceId;

    @Schema(description = "数据源名称")
    private String datasourceName;

    private String sqlText;

    private String description;

    @Schema(description = "状态：1-启用，0-停用")
    private Integer status;

    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    private List<DatasetFieldVO> fields;

    private List<DatasetParamVO> params;

    @Schema(description = "数据过滤规则列表")
    private List<FilterRuleRequest> filterRules;
}
