package com.lowcode.viz.module.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * 预览结果的列定义：前端结果表格按此顺序渲染。
 */
@Getter
@Setter
@Schema(description = "预览结果列")
public class DatasetPreviewColumnVO {

    /** 列名，与 rows 中的 key 一致 */
    private String name;

    /** 展示名：优先取数据集字段元数据中的 columnLabel */
    private String label;

    /** 数据类型：string / number / date / boolean */
    private String dataType;

    public DatasetPreviewColumnVO() {
    }

    public DatasetPreviewColumnVO(String name, String label, String dataType) {
        this.name = name;
        this.label = label;
        this.dataType = dataType;
    }
}
