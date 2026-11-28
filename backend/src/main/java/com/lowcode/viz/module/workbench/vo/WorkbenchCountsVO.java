package com.lowcode.viz.module.workbench.vo;

import lombok.Getter;
import lombok.Setter;

/**
 * 工作台概览统计。
 */
@Getter
@Setter
public class WorkbenchCountsVO {

    /** 数据源数量 */
    private long datasources;

    /** 数据集数量 */
    private long datasets;

    /** 页面数量 */
    private long pages;

    /** 模板数量 */
    private long templates;

    /** 分享链接数量 */
    private long shares;
}
