package com.lowcode.viz.module.page.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

/**
 * 可视化页面实体：一张大屏页面的基础信息与设计稿配置。
 * <p>画布尺寸、背景等以 JSON 形式保存在 canvas_json，由前端解析渲染。</p>
 */
@Getter
@Setter
@TableName("viz_page")
public class VizPage extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 页面名称 */
    private String name;

    private String description;

    /** 设计稿配置 JSON：{"width":1920,"height":1080,"background":"#0b1a33"} */
    private String canvasJson;

    /** 状态：1-启用，0-停用 */
    private Integer status;

    @TableLogic
    private Integer deleted;
}
