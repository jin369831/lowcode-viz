package com.lowcode.viz.module.template.vo;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 模板引用的数据集描述。
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TemplateDatasetVO {

    private Long datasetId;
    private String datasetName;
    private String datasourceType;
    private String datasourceName;
}
