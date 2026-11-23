package com.lowcode.viz.module.dataset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;

/**
 * 已保存数据集的预览请求：参数值覆盖默认值。
 */
@Getter
@Setter
@Schema(description = "已保存数据集预览请求")
public class DatasetPreviewParamsRequest {

    @Schema(description = "参数值：参数名 → 字符串值")
    private Map<String, String> params;
}
