package com.lowcode.viz.datasource.vo;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 数据源连接测试结果。
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DataSourceTestVO {

    /** 是否连接成功 */
    private boolean success;

    /** 数据库产品名，如 MySQL、H2 */
    private String productName;

    /** 数据库版本 */
    private String productVersion;

    /** 提示信息（失败时为错误摘要，不含密码） */
    private String message;
}
