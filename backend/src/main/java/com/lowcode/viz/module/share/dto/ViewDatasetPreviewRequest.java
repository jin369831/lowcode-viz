package com.lowcode.viz.module.share.dto;

import com.lowcode.viz.module.dataset.dto.ComponentFilterRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

/**
 * 查看端图表取数请求：按组件 uid 取数。
 *
 * <p>组件过滤条件由服务端从分享快照读取，客户端传入的 {@code componentFilters}
 * 仅用于兼容旧前端/便于测试，会被忽略（防止匿名用户自行去掉过滤看全量）。</p>
 */
@Getter
@Setter
@Schema(description = "查看端数据集取数请求")
public class ViewDatasetPreviewRequest {

    @Schema(description = "参数值：参数名 → 字符串值")
    private Map<String, String> params;

    @Schema(description = "组件 uid：必须属于该分享页面的快照")
    private String componentUid;

    @Schema(description = "客户端传入的组件过滤条件（忽略，仅从快照读取）")
    private List<ComponentFilterRequest> componentFilters;
}
