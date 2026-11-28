package com.lowcode.viz.module.dataset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 过滤规则校验请求体（validate-filters）。
 */
@Getter
@Setter
@Schema(description = "过滤规则校验请求")
public class FilterRulesRequest {

    @Valid
    @Size(max = 10, message = "过滤规则最多 10 条")
    @Schema(description = "待校验的过滤规则")
    private List<FilterRuleRequest> filterRules;
}
