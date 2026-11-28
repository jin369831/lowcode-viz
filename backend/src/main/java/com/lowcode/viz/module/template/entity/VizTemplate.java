package com.lowcode.viz.module.template.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

/**
 * 可视化模板（整页模板或单组件模板）。
 */
@Getter
@Setter
@TableName("viz_template")
public class VizTemplate extends BaseEntity {

    public static final String TYPE_PAGE = "PAGE";
    public static final String TYPE_COMPONENT = "COMPONENT";

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    /** PAGE / COMPONENT */
    private String type;

    private Long categoryId;

    private String description;

    /** 标签，逗号分隔 */
    private String tags;

    /** 快照 JSON，结构由 SnapshotCodec 定义 */
    private String snapshotJson;

    /** 引用数据集清单 JSON */
    private String datasetsJson;

    /** 来源页面 id，手工创建时为空 */
    private Long sourcePageId;

    /** 是否内置：1-是，0-否；内置模板仅 ADMIN 可改删 */
    private Integer builtin;

    /** 状态：1-已上架，0-已下架 */
    private Integer status;

    /** 被使用（实例化）次数 */
    private Integer useCount;

    @TableLogic
    private Integer deleted;
}
