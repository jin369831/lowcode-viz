package com.lowcode.viz.module.page;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.page.component.ComponentValidator;
import com.lowcode.viz.module.page.dto.PageComponentRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 页面组件校验器单元测试：覆盖类型、uid、坐标尺寸与数据绑定规则。
 */
class ComponentValidatorTest {

    private final ComponentValidator validator = new ComponentValidator();

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final ObjectNode canvas = canvas(1920, 1080);

    @Test
    @DisplayName("合法的图表组件与文本组件可以通过校验")
    void validComponents_pass() {
        assertThatCode(() -> validator.validateComponents(List.of(
                chart("c1", "BAR", 40, 40, 560, 320, dataBinding(1L, "region", "SUM")),
                text("c2", 40, 400, 560, 120)), canvas)).doesNotThrowAnyException();
        // TEXT 即使带有数据也可以保存（不做数据绑定校验）
        assertThatCode(() -> validator.validateComponents(List.of(
                text("c3", 0, 0, 100, 100)), canvas)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("未知组件类型被拒绝")
    void unknownType_rejected() {
        assertThatThrownBy(() -> validator.validateComponents(List.of(
                chart("c1", "GAUGE", 40, 40, 560, 320, null)), canvas))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不支持的组件类型：GAUGE");
    }

    @Test
    @DisplayName("页面内 uid 重复被拒绝")
    void duplicateUid_rejected() {
        assertThatThrownBy(() -> validator.validateComponents(List.of(
                chart("dup", "BAR", 0, 0, 100, 100, null),
                chart("dup", "LINE", 200, 0, 100, 100, null)), canvas))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("组件 uid 重复：dup");
    }

    @Test
    @DisplayName("宽高必须大于 0")
    void nonPositiveSize_rejected() {
        assertThatThrownBy(() -> validator.validateComponents(List.of(
                chart("c1", "BAR", 0, 0, 0, 100, null)), canvas))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("宽度必须大于 0");
        assertThatThrownBy(() -> validator.validateComponents(List.of(
                chart("c1", "BAR", 0, 0, 100, 0, null)), canvas))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("高度必须大于 0");
    }

    @Test
    @DisplayName("组件超出画布范围被拒绝")
    void outOfCanvas_rejected() {
        assertThatThrownBy(() -> validator.validateComponents(List.of(
                chart("c1", "BAR", 1800, 0, 200, 100, null)), canvas))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("宽度超出画布范围");
    }

    @Test
    @DisplayName("图表组件缺少指标被拒绝")
    void chartMissingMetrics_rejected() {
        Map<String, Object> data = Map.of("datasetId", 1, "dimensionField", "region");
        assertThatThrownBy(() -> validator.validateComponents(List.of(
                chart("c1", "BAR", 0, 0, 100, 100, data)), canvas))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("数据绑定缺少指标");
    }

    @Test
    @DisplayName("聚合方式不在允许集合内被拒绝")
    void invalidAggregation_rejected() {
        Map<String, Object> data = dataBinding(1L, "region", "MEDIAN");
        assertThatThrownBy(() -> validator.validateComponents(List.of(
                chart("c1", "PIE", 0, 0, 100, 100, data)), canvas))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("聚合方式不支持：MEDIAN");
    }

    @Test
    @DisplayName("坐标负数被拒绝（服务端兜底校验）")
    void negativeCoordinate_rejected() {
        assertThatThrownBy(() -> validator.validateComponents(List.of(
                chart("c1", "BAR", -1, 0, 100, 100, null)), canvas))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("坐标不能为负数");
    }

    @Test
    @DisplayName("data 为空对象视为未绑定，允许保存半成品")
    void emptyData_allowed() {
        assertThatCode(() -> validator.validateComponents(List.of(
                chart("c1", "BAR", 0, 0, 100, 100, Map.of())), canvas)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("datasetId 为空视为待重新绑定（模板实例化后），允许保存并保留已配置指标")
    void missingDatasetId_allowedAsPendingRebind() {
        Map<String, Object> data = Map.of(
                "datasetId", com.fasterxml.jackson.databind.node.NullNode.getInstance(),
                "dimensionField", "region",
                "metrics", List.of(Map.of("field", "amount", "label", "金额", "agg", "SUM")));
        assertThatCode(() -> validator.validateComponents(List.of(
                chart("c1", "BAR", 0, 0, 100, 100, data)), canvas)).doesNotThrowAnyException();
    }

    private ObjectNode canvas(int width, int height) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("width", width);
        node.put("height", height);
        return node;
    }

    private PageComponentRequest chart(String uid, String type, int x, int y, int w, int h,
                                       Object data) {
        PageComponentRequest request = base(uid, type, x, y, w, h);
        request.setData(objectMapper.valueToTree(data));
        return request;
    }

    private PageComponentRequest text(String uid, int x, int y, int w, int h) {
        return base(uid, "TEXT", x, y, w, h);
    }

    private PageComponentRequest base(String uid, String type, int x, int y, int w, int h) {
        PageComponentRequest request = new PageComponentRequest();
        request.setUid(uid);
        request.setCompType(type);
        request.setName(type + "组件");
        request.setX(x);
        request.setY(y);
        request.setW(w);
        request.setH(h);
        return request;
    }

    private Map<String, Object> dataBinding(long datasetId, String dimensionField, String agg) {
        return Map.of("datasetId", datasetId,
                "dimensionField", dimensionField,
                "metrics", List.of(Map.of("field", "amount", "agg", agg)));
    }
}
