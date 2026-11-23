package com.lowcode.viz.module.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据集字段元数据视图。
 */
@Getter
@Setter
@Schema(description = "数据集字段")
public class DatasetFieldVO {

    private Long id;

    private String columnName;

    private String columnLabel;

    private String dataType;

    private String fieldRole;

    private String format;

    private Integer sortNo;
}
