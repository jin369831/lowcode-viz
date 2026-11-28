package com.lowcode.viz.module.dataset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

/**
 * 已保存数据集的预览请求：参数值覆盖默认值；可选传入过滤规则用于「保存前试过滤」。
 */
@Getter
@Setter
@Schema(description = "已保存数据集预览请求")
public class DatasetPreviewParamsRequest {

    @Schema(description = "参数值：参数名 → 字符串值")
    private Map<String, String> params;

    @Schema(description = "过滤规则覆盖（不传则使用数据集已保存的规则）")
    private List<FilterRuleRequest> filterRules;

    @Valid
    @Size(max = 10, message = "组件过滤条件最多 10 条")
    @Schema(description = "组件级过滤条件（在数据集规则之后叠加，多条件 AND）")
    private List<ComponentFilterRequest> componentFilters;
}
