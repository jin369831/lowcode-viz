package com.lowcode.viz.module.dataset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据集字段元数据请求（新增/修改数据集时随整体提交）。
 */
@Getter
@Setter
@Schema(description = "数据集字段")
public class DatasetFieldRequest {

    @NotBlank(message = "字段名不能为空")
    @Size(max = 64, message = "字段名长度不能超过 64")
    private String columnName;

    @Size(max = 64, message = "字段展示名长度不能超过 64")
    private String columnLabel;

    @Pattern(regexp = "string|number|date|boolean", message = "字段类型仅支持 string/number/date/boolean")
    private String dataType;

    @Pattern(regexp = "DIMENSION|MEASURE", message = "字段角色仅支持 DIMENSION/MEASURE")
    private String fieldRole;

    @Pattern(regexp = "number|percent|date|datetime", message = "格式化仅支持 number/percent/date/datetime")
    private String format;

    private Integer sortNo;
}
