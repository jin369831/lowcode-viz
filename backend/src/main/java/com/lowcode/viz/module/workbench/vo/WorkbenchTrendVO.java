package com.lowcode.viz.module.workbench.vo;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 最近 7 天新建趋势：dates 与 pages / datasets 一一对应，缺失日期补 0。
 */
@Getter
@Setter
public class WorkbenchTrendVO {

    /** 日期列表，yyyy-MM-dd，含今天共 7 天，按时间升序 */
    private List<String> dates = new ArrayList<>();

    /** 每天新建的页面数 */
    private List<Long> pages = new ArrayList<>();

    /** 每天新建的数据集数 */
    private List<Long> datasets = new ArrayList<>();
}
