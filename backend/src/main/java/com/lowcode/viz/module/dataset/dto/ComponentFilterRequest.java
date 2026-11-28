package com.lowcode.viz.module.dataset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 组件级过滤条件：对数据集查询结果再追加一行条件（多条件 AND）。
 *
 * <p>字段名按 SQL 结果列名匹配（不区分大小写）；操作符见
 * {@code ComponentFilterEvaluator}，例如 EQ/NE/GT/IN/IS_NULL 等。</p>
 */
@Getter
@Setter
@Schema(description = "组件级过滤条件")
public class ComponentFilterRequest {

    @Size(max = 64, message = "字段名不能超过 64 个字符")
    @Schema(description = "SQL 结果列名（不区分大小写）")
    private String field;

    @Size(max = 16, message = "操作符不能超过 16 个字符")
    @Schema(description = "操作符：EQ/NE/GT/GE/LT/LE/CONTAINS/STARTS_WITH/ENDS_WITH/IN/IS_NULL/NOT_NULL")
    private String op;

    @Size(max = 200, message = "过滤值不能超过 200 个字符")
    @Schema(description = "过滤值；IN 用英文逗号分隔；IS_NULL/NOT_NULL 可空")
    private String value;
}
