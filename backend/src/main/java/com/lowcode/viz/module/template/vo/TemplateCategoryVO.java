package com.lowcode.viz.module.template.vo;

import lombok.Getter;
import lombok.Setter;

/**
 * 模板分类展示对象。
 */
@Getter
@Setter
public class TemplateCategoryVO {

    private Long id;
    private String name;
    private Integer sort;
    private Integer status;
    /** 分类下的模板数量（列表接口返回，用于前端禁用删除） */
    private Long templateCount;
}
