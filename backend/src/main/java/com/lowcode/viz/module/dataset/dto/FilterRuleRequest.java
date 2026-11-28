package com.lowcode.viz.module.dataset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 单条数据过滤规则。
 *
 * <p>多条规则之间为 AND 关系；enabled=false 的规则在预览时忽略。</p>
 */
@Getter
@Setter
@Schema(description = "数据过滤规则")
public class FilterRuleRequest {

    @Size(max = 50, message = "过滤规则名称不能超过 50 个字符")
    @Schema(description = "规则名称，用于错误提示", example = "金额大于100")
    private String name;

    @NotBlank(message = "过滤规则表达式不能为空")
    @Size(max = 500, message = "过滤规则表达式不能超过 500 个字符")
    @Schema(description = "过滤表达式", example = "AMOUNT > 100")
    private String expression;

    @Schema(description = "是否启用，缺省为 true")
    private Boolean enabled;
}
