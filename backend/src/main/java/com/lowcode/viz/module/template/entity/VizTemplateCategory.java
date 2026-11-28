package com.lowcode.viz.module.template.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

/**
 * 模板分类。
 */
@Getter
@Setter
@TableName("viz_template_category")
public class VizTemplateCategory extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 分类名称，全局唯一 */
    private String name;

    /** 排序值，越小越靠前 */
    private Integer sort;

    /** 状态：1-启用，0-停用 */
    private Integer status;

    @TableLogic
    private Integer deleted;
}
