package com.lowcode.viz.module.page.snapshot;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 快照中的页面基础信息。canvas 为设计稿配置（宽高、背景色等），为空时使用默认 1920×1080。
 */
public record PageMeta(String name, String description, JsonNode canvas) {
}
