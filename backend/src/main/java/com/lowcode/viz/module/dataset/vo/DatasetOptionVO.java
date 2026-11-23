package com.lowcode.viz.module.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据集下拉选项。
 */
@Getter
@Setter
@AllArgsConstructor
@Schema(description = "数据集选项")
public class DatasetOptionVO {

    private Long id;

    private String name;
}
