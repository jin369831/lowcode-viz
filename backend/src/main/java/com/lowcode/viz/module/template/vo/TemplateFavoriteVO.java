package com.lowcode.viz.module.template.vo;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 收藏/取消收藏响应。
 */
@Getter
@AllArgsConstructor
public class TemplateFavoriteVO {

    private Boolean favorite;

    private Long favorites;
}
