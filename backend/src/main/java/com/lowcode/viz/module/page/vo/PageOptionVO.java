package com.lowcode.viz.module.page.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * 页面下拉选项。
 */
@Getter
@Setter
@AllArgsConstructor
@Schema(description = "页面下拉选项")
public class PageOptionVO {

    private Long id;

    private String name;
}
