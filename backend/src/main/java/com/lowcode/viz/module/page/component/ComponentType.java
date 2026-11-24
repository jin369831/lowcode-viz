package com.lowcode.viz.module.page.component;

import com.lowcode.viz.common.BusinessException;

import java.util.Locale;

/**
 * 组件类型枚举：与前端组件库、契约 §3 保持一一对应。
 * <p>TEXT / IMAGE 为纯展示组件，不要求数据绑定；其余为图表类组件。</p>
 */
public enum ComponentType {

    BAR(true),
    LINE(true),
    PIE(true),
    TABLE(true),
    TEXT(false),
    IMAGE(false),
    STAT(true);

    /** 是否需要数据绑定 */
    private final boolean requiresDataset;

    ComponentType(boolean requiresDataset) {
        this.requiresDataset = requiresDataset;
    }

    public boolean requiresDataset() {
        return requiresDataset;
    }

    /** 解析类型编码（忽略大小写）；未知类型抛 400，保持历史错误文案 */
    public static ComponentType from(String raw) {
        if (raw == null) {
            throw new BusinessException("不支持的组件类型：null");
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessException("不支持的组件类型：" + raw);
        }
    }
}
