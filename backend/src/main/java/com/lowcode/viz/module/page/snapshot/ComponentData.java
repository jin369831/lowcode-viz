package com.lowcode.viz.module.page.snapshot;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 快照中的组件数据：只保留渲染与保存所需的字段，组件 id 由数据库生成。
 *
 * @param props 样式与展示配置，缺失时为空对象
 * @param data  数据绑定，缺失时为 null（允许保存未绑定数据的半成品）
 */
public record ComponentData(String uid, String compType, String name,
                            int x, int y, int w, int h, int zIndex,
                            JsonNode props, JsonNode data) {
}
