package com.lowcode.viz.datasource.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 数据源视图对象。
 * <p>出于安全考虑：只返回 hasPassword 标记，绝不返回密码明文或密文。</p>
 */
@Getter
@Setter
@Schema(description = "数据源信息")
public class DataSourceVO {

    private Long id;

    private String name;

    private String type;

    private String host;

    private Integer port;

    private String databaseName;

    private String username;

    private Integer poolMax;

    private Integer poolTimeout;

    @Schema(description = "状态：1-启用，0-停用")
    private Integer status;

    private String remark;

    @Schema(description = "是否已保存密码")
    private Boolean hasPassword;

    private LocalDateTime lastCheckTime;

    @Schema(description = "最近一次连接测试是否成功")
    private Boolean lastCheckOk;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
