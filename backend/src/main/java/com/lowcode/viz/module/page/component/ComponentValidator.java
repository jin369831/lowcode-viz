package com.lowcode.viz.module.page.component;

import com.fasterxml.jackson.databind.JsonNode;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.page.dto.PageComponentRequest;
import com.lowcode.viz.module.page.dto.PageSaveRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 页面组件校验器：保存页面、整页保存组件、版本恢复前统一校验，避免脏数据落库。
 * <p>校验项：uid 非空且页面内唯一、类型已知、坐标非负、宽高为正且不超出画布、
 * 图表类组件一旦绑定数据则必须给出数据集、维度字段与指标（聚合方式需在允许集合内）。</p>
 * <p>失败统一抛 400，文案形如「组件第 N 个：宽度必须大于 0」，便于前端定位。</p>
 */
@Component
public class ComponentValidator {

    /** 画布缺省尺寸（与契约一致） */
    private static final int DEFAULT_CANVAS_WIDTH = 1920;

    private static final int DEFAULT_CANVAS_HEIGHT = 1080;

    private static final Set<String> ALLOWED_AGGREGATIONS =
            Set.of("NONE", "SUM", "AVG", "COUNT", "MAX", "MIN");

    /** 校验整页保存请求（组件可空） */
    public void validate(PageSaveRequest request) {
        if (request == null) {
            return;
        }
        validateComponents(request.getComponents(), request.getCanvas());
    }

    /**
     * 校验组件列表。
     *
     * @param components 组件列表，null / 空表示不保存组件
     * @param canvas     画布配置，null 时使用 1920×1080
     */
    public void validateComponents(List<PageComponentRequest> components, JsonNode canvas) {
        if (components == null || components.isEmpty()) {
            return;
        }
        int canvasWidth = positiveInt(canvas, "width", DEFAULT_CANVAS_WIDTH);
        int canvasHeight = positiveInt(canvas, "height", DEFAULT_CANVAS_HEIGHT);

        Set<String> uids = new HashSet<>();
        for (int index = 0; index < components.size(); index++) {
            PageComponentRequest component = components.get(index);
            String prefix = "组件第 " + (index + 1) + " 个：";
            String uid = component.getUid() == null ? "" : component.getUid().trim();
            if (!StringUtils.hasText(uid)) {
                throw new BusinessException(prefix + "uid 不能为空");
            }
            if (!uids.add(uid)) {
                throw new BusinessException("组件 uid 重复：" + uid);
            }

            ComponentType type = ComponentType.from(component.getCompType());
            int x = component.getX() == null ? 0 : component.getX();
            int y = component.getY() == null ? 0 : component.getY();
            int width = component.getW() == null ? 0 : component.getW();
            int height = component.getH() == null ? 0 : component.getH();

            if (x < 0 || y < 0) {
                throw new BusinessException(prefix + "坐标不能为负数");
            }
            if (width <= 0) {
                throw new BusinessException(prefix + "宽度必须大于 0");
            }
            if (height <= 0) {
                throw new BusinessException(prefix + "高度必须大于 0");
            }
            if (x + width > canvasWidth) {
                throw new BusinessException(prefix + "宽度超出画布范围");
            }
            if (y + height > canvasHeight) {
                throw new BusinessException(prefix + "高度超出画布范围");
            }

            if (type.requiresDataset()) {
                validateDataBinding(component.getData(), prefix);
            }
        }
    }

    /**
     * 图表类组件的数据绑定校验：未绑定（data 为空）时允许保存半成品；
     * 一旦提供 data，则 datasetId、dimensionField、metrics 必须齐全。
     * <p>例外：{@code datasetId} 为空视为「待重新绑定」（模板实例化后目标环境没有同名数据集），
     * 允许保存，由前端提示用户重新选择数据集。</p>
     */
    private void validateDataBinding(JsonNode data, String prefix) {
        if (data == null || data.isNull() || !data.isObject() || data.isEmpty()) {
            return;
        }
        if (data.path("datasetId").asLong(0L) <= 0L) {
            // 待重新绑定：保留用户已配置的维度/指标，不阻断保存
            return;
        }
        if (!StringUtils.hasText(data.path("dimensionField").asText(""))) {
            throw new BusinessException(prefix + "数据绑定缺少维度字段");
        }
        JsonNode metrics = data.path("metrics");
        if (!metrics.isArray() || metrics.isEmpty()) {
            throw new BusinessException(prefix + "数据绑定缺少指标");
        }
        for (JsonNode metric : metrics) {
            String aggregation = metric.path("agg").asText("NONE").trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_AGGREGATIONS.contains(aggregation)) {
                throw new BusinessException(prefix + "聚合方式不支持：" + metric.path("agg").asText());
            }
        }
    }

    private int positiveInt(JsonNode canvas, String field, int fallback) {
        if (canvas == null || !canvas.isObject()) {
            return fallback;
        }
        int value = canvas.path(field).asInt(0);
        return value > 0 ? value : fallback;
    }
}
