package com.lowcode.viz.module.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * 过滤规则校验结果。
 */
@Getter
@Setter
@AllArgsConstructor
@Schema(description = "过滤规则校验结果")
public class ValidateFiltersVO {

    @Schema(description = "是否全部合法")
    private Boolean valid;
}
