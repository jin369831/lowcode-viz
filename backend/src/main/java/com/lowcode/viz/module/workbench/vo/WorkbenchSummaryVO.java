package com.lowcode.viz.module.workbench.vo;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 工作台概览接口 /api/workbench/summary 的响应数据。
 */
@Getter
@Setter
public class WorkbenchSummaryVO {

    private WorkbenchCountsVO counts = new WorkbenchCountsVO();

    private WorkbenchTrendVO trend = new WorkbenchTrendVO();

    /** 最近编辑的页面，最多 5 条 */
    private List<RecentPageVO> recentPages = new ArrayList<>();

    /** 最近编辑的数据集，最多 5 条 */
    private List<RecentDatasetVO> recentDatasets = new ArrayList<>();
}
