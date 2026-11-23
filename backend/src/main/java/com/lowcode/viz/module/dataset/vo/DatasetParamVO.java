package com.lowcode.viz.module.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据集参数元数据视图。
 */
@Getter
@Setter
@Schema(description = "数据集参数")
public class DatasetParamVO {

    private Long id;

    private String paramName;

    private String paramLabel;

    private String paramType;

    private String defaultValue;

    @Schema(description = "是否必填")
    private Boolean required;

    private Integer sortNo;
}
