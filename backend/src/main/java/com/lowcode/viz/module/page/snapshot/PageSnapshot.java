package com.lowcode.viz.module.page.snapshot;

import java.util.List;

/**
 * 页面快照：发布版本、整页模板与组件模板共用的结构。
 * <p>只描述结构与版本号，不包含页面 id、版本号、模板 id 等业务字段（这些由调用方自行处理）。</p>
 *
 * @param schemaVersion 快照协议版本，当前为 1
 * @param page          页面基础信息
 * @param components    组件列表，顺序即渲染顺序
 */
public record PageSnapshot(int schemaVersion, PageMeta page, List<ComponentData> components) {

    public PageSnapshot {
        components = components == null ? List.of() : List.copyOf(components);
    }
}
