package com.lowcode.viz.module.dataset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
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
}
