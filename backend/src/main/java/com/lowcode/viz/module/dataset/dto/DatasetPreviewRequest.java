package com.lowcode.viz.module.dataset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

/**
 * 即时预览请求：未保存的 SQL 与参数（参数名 → 参数值）。
 */
@Getter
@Setter
@Schema(description = "数据集即时预览请求")
public class DatasetPreviewRequest {

    @NotNull(message = "数据源不能为空")
    private Long datasourceId;

    @NotBlank(message = "SQL 不能为空")
    @Size(max = 20000, message = "SQL 长度不能超过 20000")
    private String sqlText;

    @Schema(description = "参数值：参数名 → 字符串值")
    private Map<String, String> params;

    @Valid
    @Size(max = 10, message = "过滤规则最多 10 条")
    @Schema(description = "即时预览时应用的过滤规则（多规则 AND）")
    private List<FilterRuleRequest> filterRules;

    @Valid
    @Size(max = 10, message = "组件过滤条件最多 10 条")
    @Schema(description = "组件级过滤条件（在数据集规则之后叠加，多条件 AND）")
    private List<ComponentFilterRequest> componentFilters;
}
