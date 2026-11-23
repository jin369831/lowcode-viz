package com.lowcode.viz.datasource.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据源连接测试结果。
 * <p>连接失败不抛异常，返回 success=false 与友好提示，便于前端直接展示。</p>
 */
@Getter
@Setter
@Schema(description = "数据源连接测试结果")
public class DataSourceTestVO {

    @Schema(description = "是否连接成功")
    private Boolean success;

    @Schema(description = "友好提示信息")
    private String message;

    @Schema(description = "数据库产品名")
    private String productName;

    @Schema(description = "数据库版本")
    private String productVersion;

    @Schema(description = "耗时（毫秒）")
    private Long latencyMs;

    public DataSourceTestVO() {
    }

    public DataSourceTestVO(Boolean success, String message, String productName,
                            String productVersion, Long latencyMs) {
        this.success = success;
        this.message = message;
        this.productName = productName;
        this.productVersion = productVersion;
        this.latencyMs = latencyMs;
    }
}
