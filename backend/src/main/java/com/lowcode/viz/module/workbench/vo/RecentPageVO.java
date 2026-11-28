package com.lowcode.viz.module.workbench.vo;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 工作台「最近编辑的页面」列表项。
 */
@Getter
@Setter
public class RecentPageVO {

    private Long id;

    private String name;

    /** 状态：1-启用，0-停用 */
    private Integer status;

    /** 页面组件数量 */
    private long componentCount;

    /** 更新时间，序列化为 yyyy-MM-dd HH:mm:ss */
    private LocalDateTime updateTime;
}
