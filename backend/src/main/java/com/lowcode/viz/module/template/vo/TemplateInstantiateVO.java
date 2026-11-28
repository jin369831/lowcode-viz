package com.lowcode.viz.module.template.vo;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 模板实例化结果。
 */
@Getter
@Setter
@AllArgsConstructor
public class TemplateInstantiateVO {

    private Long pageId;

    private List<UnresolvedBindingVO> unresolvedBindings;
}
