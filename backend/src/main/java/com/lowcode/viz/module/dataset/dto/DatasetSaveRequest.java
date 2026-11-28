package com.lowcode.viz.module.dataset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 新增/修改数据集请求体。
 * <p>fields/params 不含 id，保存时由后端整体重建。</p>
 */
@Getter
@Setter
@Schema(description = "数据集保存请求")
public class DatasetSaveRequest {

    @NotBlank(message = "数据集名称不能为空")
    @Size(max = 64, message = "数据集名称长度不能超过 64")
    private String name;

    @NotNull(message = "数据源不能为空")
    private Long datasourceId;

    @NotBlank(message = "SQL 不能为空")
    @Size(max = 20000, message = "SQL 长度不能超过 20000")
    private String sqlText;

    @Size(max = 255, message = "备注长度不能超过 255")
    private String description;

    @Schema(description = "状态：1-启用，0-停用，缺省为 1")
    private Integer status;

    @Valid
    @Schema(description = "字段元数据列表")
    private List<DatasetFieldRequest> fields;

    @Valid
    @Schema(description = "参数元数据列表")
    private List<DatasetParamRequest> params;

    @Valid
    @Size(max = 10, message = "过滤规则最多 10 条")
    @Schema(description = "数据过滤规则列表，多规则为 AND 关系")
    private List<FilterRuleRequest> filterRules;
}
