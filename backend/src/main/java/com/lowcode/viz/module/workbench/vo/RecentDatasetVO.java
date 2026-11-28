package com.lowcode.viz.module.workbench.vo;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 工作台「最近的数据集」列表项。
 */
@Getter
@Setter
public class RecentDatasetVO {

    private Long id;

    private String name;

    /** 所属数据源名称；数据源已删除时返回 null */
    private String datasourceName;

    /** 状态：1-启用，0-停用 */
    private Integer status;

    /** 更新时间，序列化为 yyyy-MM-dd HH:mm:ss */
    private LocalDateTime updateTime;
}
