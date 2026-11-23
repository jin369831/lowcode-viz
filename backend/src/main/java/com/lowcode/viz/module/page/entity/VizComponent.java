package com.lowcode.viz.module.page.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

/**
 * 页面组件实例：画布上的一个图表/文本/图片等元素。
 * <p>保存页面时组件整体重建（逻辑删除旧的、插入新的），因此 id 每次保存都会变化，
 * 前端以 uid 作为组件在页面内的稳定标识。</p>
 */
@Getter
@Setter
@TableName("viz_component")
public class VizComponent extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属页面 id */
    private Long pageId;

    /** 前端生成的组件唯一键，页面内唯一 */
    private String uid;

    /** 组件类型：BAR/LINE/PIE/TABLE/TEXT/IMAGE/STAT */
    private String compType;

    /** 组件显示名（图层列表用） */
    private String name;

    /** 画布横坐标（px，设计稿坐标系） */
    private Integer x;

    /** 画布纵坐标（px） */
    private Integer y;

    /** 宽度（px） */
    private Integer w;

    /** 高度（px） */
    private Integer h;

    /** 层级，数值越大越靠上 */
    private Integer zIndex;

    /** 样式与展示配置 JSON */
    private String propsJson;

    /** 数据绑定 JSON（文本/图片组件为空） */
    private String dataJson;

    /** 顺序 */
    private Integer sortNo;

    @TableLogic
    private Integer deleted;
}
