package com.lowcode.viz.module.template.vo;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据集未匹配明细：实例化后组件的数据集绑定被清空。
 */
@Getter
@Setter
@AllArgsConstructor
public class UnresolvedBindingVO {

    private String uid;
    private String compType;
    private String datasetName;
    private String reason;
}
