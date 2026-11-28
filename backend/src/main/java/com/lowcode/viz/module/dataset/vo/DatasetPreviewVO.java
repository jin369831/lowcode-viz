package com.lowcode.viz.module.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

/**
 * 预览结果：列定义、行数据、行数、是否被截断、耗时。
 */
@Getter
@Setter
@Schema(description = "数据集预览结果")
public class DatasetPreviewVO {

    private List<DatasetPreviewColumnVO> columns;

    @Schema(description = "行数据：列名 → 值")
    private List<Map<String, Object>> rows;

    @Schema(description = "实际返回行数（最多 200）")
    private Integer rowCount;

    @Schema(description = "过滤前的查询行数（最多统计 500 行）")
    private Integer totalRows;

    @Schema(description = "过滤并截断后实际返回的行数（最多 200）")
    private Integer returnedRows;

    @Schema(description = "过滤后行数超过 200 时为 true")
    private Boolean truncated;

    @Schema(description = "执行耗时（毫秒）")
    private Long elapsedMs;
}
