package com.lowcode.viz.module.system.vo;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * 字典下拉选项：{label,value,tagType}。
 */
@Getter
@Setter
@AllArgsConstructor
public class DictOptionVO {

    private String label;

    private String value;

    private String tagType;
}
