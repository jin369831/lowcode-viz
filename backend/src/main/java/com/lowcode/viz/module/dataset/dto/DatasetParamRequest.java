package com.lowcode.viz.module.dataset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据集参数元数据请求：参数名对应 SQL 中的 :name 占位。
 */
@Getter
@Setter
@Schema(description = "数据集参数")
public class DatasetParamRequest {

    @NotBlank(message = "参数名不能为空")
    @Pattern(regexp = "^[A-Za-z_][A-Za-z0-9_]*$", message = "参数名只允许字母/数字/下划线，且不能以数字开头")
    @Size(max = 64, message = "参数名长度不能超过 64")
    private String paramName;

    @Size(max = 64, message = "参数展示名长度不能超过 64")
    private String paramLabel;

    @Pattern(regexp = "STRING|NUMBER|DATE", message = "参数类型仅支持 STRING/NUMBER/DATE")
    private String paramType;

    @Size(max = 255, message = "默认值长度不能超过 255")
    private String defaultValue;

    @Schema(description = "是否必填")
    private Boolean required;

    private Integer sortNo;
}
