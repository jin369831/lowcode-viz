package com.lowcode.viz.module.page;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.module.page.entity.VizComponent;
import com.lowcode.viz.module.page.mapper.VizComponentMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 可视化页面接口测试：页面 CRUD、组件整体替换、JSON 往返、权限与参数校验。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private VizComponentMapper componentMapper;

    private String adminToken;

    private String designerToken;

    private String viewerToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin");
        designerToken = login("designer");
        viewerToken = login("viewer");
    }

    @Test
    @DisplayName("新建页面保存画布与组件，详情可完整回读")
    void create_persistsCanvasAndComponents() throws Exception {
        String name = "销售大屏-" + suffix();
        long pageId = createPage(adminToken, name, List.of(
                component("c-8f3a", "BAR", "区域销售额",
                        barProps("区域销售额"), dataBinding(1L, "region")),
                component("c-text", "TEXT", "标题", textProps("销售概览"), null)));

        MvcResult result = mockMvc.perform(get("/api/pages/{id}", pageId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("name").asText()).isEqualTo(name);
        assertThat(data.path("canvas").path("width").asInt()).isEqualTo(1920);
        assertThat(data.path("canvas").path("height").asInt()).isEqualTo(1080);
        assertThat(data.path("canvas").path("background").asText()).isEqualTo("#0b1a33");
        assertThat(data.path("components")).hasSize(2);

        JsonNode bar = data.path("components").get(0);
        assertThat(bar.path("uid").asText()).isEqualTo("c-8f3a");
        assertThat(bar.path("compType").asText()).isEqualTo("BAR");
        assertThat(bar.path("x").asInt()).isEqualTo(40);
        assertThat(bar.path("props").path("showLegend").asBoolean()).isTrue();
        assertThat(bar.path("props").path("title").asText()).isEqualTo("区域销售额");
        assertThat(bar.path("data").path("datasetId").asLong()).isEqualTo(1L);
        assertThat(bar.path("data").path("metrics").get(0).path("agg").asText()).isEqualTo("SUM");
        // 组件视图不含数据库主键
        assertThat(bar.has("id")).isFalse();

        JsonNode text = data.path("components").get(1);
        assertThat(text.path("compType").asText()).isEqualTo("TEXT");
        assertThat(text.path("props").path("content").asText()).isEqualTo("销售概览");
    }

    @Test
    @DisplayName("分页列表返回统一结构并给出组件数量")
    void list_returnsPagedStructureWithComponentCount() throws Exception {
        String name = "列表页-" + suffix();
        long pageId = createPage(adminToken, name, List.of(
                component("c-1", "BAR", "柱状图", barProps("柱"), null),
                component("c-2", "PIE", "饼图", pieProps("饼"), null)));

        MvcResult result = mockMvc.perform(get("/api/pages")
                        .header("Authorization", bearer(adminToken))
                        .param("pageNum", "1").param("pageSize", "5")
                        .param("keyword", name))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("total").asLong()).isEqualTo(1);
        assertThat(data.path("pageNum").asInt()).isEqualTo(1);
        assertThat(data.path("pageSize").asInt()).isEqualTo(5);
        JsonNode record = data.path("records").get(0);
        assertThat(record.path("id").asLong()).isEqualTo(pageId);
        assertThat(record.path("componentCount").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("整体保存页面：画布与组件替换式重建")
    void update_replacesCanvasAndComponents() throws Exception {
        long pageId = createPage(adminToken, "编辑页-" + suffix(), List.of(
                component("c-old", "BAR", "旧柱状", barProps("旧柱"), null)));

        Map<String, Object> body = pageBody("编辑页改名-" + suffix(), List.of(
                component("c-new", "LINE", "新折线", lineProps("新线"), null)));
        ((Map<String, Object>) body.get("canvas")).put("width", 2560);
        ((Map<String, Object>) body.get("canvas")).put("height", 1440);

        MvcResult result = mockMvc.perform(put("/api/pages/{id}", pageId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("name").asText()).startsWith("编辑页改名-");
        assertThat(data.path("canvas").path("width").asInt()).isEqualTo(2560);
        assertThat(data.path("components")).hasSize(1);
        assertThat(data.path("components").get(0).path("uid").asText()).isEqualTo("c-new");
        assertThat(data.path("components").get(0).path("compType").asText()).isEqualTo("LINE");

        // 旧组件已逻辑删除，不再出现在详情中
        assertThat(componentMapper.selectCount(new LambdaQueryWrapper<VizComponent>()
                .eq(VizComponent::getPageId, pageId))).isEqualTo(1L);
    }

    @Test
    @DisplayName("仅保存组件接口：替换组件但保留页面基础信息")
    void saveComponents_replacesOnlyComponents() throws Exception {
        String name = "只存组件页-" + suffix();
        long pageId = createPage(adminToken, name, List.of(
                component("c-1", "BAR", "柱状图", barProps("柱"), null)));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("components", List.of(
                component("c-a", "TABLE", "表格", tableProps("表格"), null),
                component("c-b", "STAT", "指标卡", statProps("指标"), null),
                component("c-c", "IMAGE", "背景图", imageProps("https://example.com/a.png"), null)));

        MvcResult result = mockMvc.perform(put("/api/pages/{id}/components", pageId)
                        .header("Authorization", bearer(designerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("name").asText()).isEqualTo(name);
        assertThat(data.path("components")).hasSize(3);
        assertThat(data.path("components").get(0).path("uid").asText()).isEqualTo("c-a");
        assertThat(componentMapper.selectCount(new LambdaQueryWrapper<VizComponent>()
                .eq(VizComponent::getPageId, pageId))).isEqualTo(3L);
    }

    @Test
    @DisplayName("删除页面时组件级联逻辑删除")
    void delete_cascadesComponents() throws Exception {
        long pageId = createPage(adminToken, "待删页-" + suffix(), List.of(
                component("c-1", "BAR", "柱状图", barProps("柱"), null),
                component("c-2", "PIE", "饼图", pieProps("饼"), null)));

        mockMvc.perform(delete("/api/pages/{id}", pageId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/pages/{id}", pageId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("页面不存在"));

        assertThat(componentMapper.selectCount(new LambdaQueryWrapper<VizComponent>()
                .eq(VizComponent::getPageId, pageId))).isZero();
    }

    @Test
    @DisplayName("启停页面")
    void updateStatus_togglesStatus() throws Exception {
        long pageId = createPage(adminToken, "启停页-" + suffix(), List.of());

        mockMvc.perform(put("/api/pages/{id}/status", pageId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(get("/api/pages/{id}", pageId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andReturn();
        assertThat(json(result).path("data").path("status").asInt()).isZero();
    }

    @Test
    @DisplayName("非法组件类型返回 400")
    void invalidCompType_returns400() throws Exception {
        Map<String, Object> body = pageBody("非法组件页-" + suffix(), List.of(
                component("c-1", "GAUGE", "仪表盘", null, null)));

        mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("不支持的组件类型：GAUGE"));
    }

    @Test
    @DisplayName("组件 uid 页面内重复返回 400")
    void duplicateUid_returns400() throws Exception {
        Map<String, Object> body = pageBody("uid 重复页-" + suffix(), List.of(
                component("c-dup", "BAR", "柱状图", barProps("柱"), null),
                component("c-dup", "PIE", "饼图", pieProps("饼"), null)));

        mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("组件 uid 重复：c-dup"));
    }

    @Test
    @DisplayName("组件坐标或尺寸为负返回 400")
    void negativeCoordinate_returns400() throws Exception {
        Map<String, Object> comp = component("c-1", "BAR", "柱状图", barProps("柱"), null);
        comp.put("x", -1);
        Map<String, Object> body = pageBody("负坐标页-" + suffix(), List.of(comp));

        mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("非负")));
    }

    @Test
    @DisplayName("页面名称为空返回 400")
    void blankName_returns400() throws Exception {
        Map<String, Object> body = pageBody("", List.of());
        mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("权限：viewer 无页面写权限，匿名 401，designer 可编辑")
    void permissions_areEnforced() throws Exception {
        long pageId = createPage(adminToken, "权限页-" + suffix(), List.of());

        // viewer 只有 page:list
        mockMvc.perform(get("/api/pages").header("Authorization", bearer(viewerToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(viewerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pageBody("viewer 建页", List.of()))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/pages/{id}", pageId)
                        .header("Authorization", bearer(viewerToken)))
                .andExpect(status().isForbidden());

        // 匿名访问 401
        mockMvc.perform(get("/api/pages")).andExpect(status().isUnauthorized());

        // designer 具备 page:* 权限
        Map<String, Object> body = pageBody("设计者建页-" + suffix(), List.of());
        mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(designerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("页面 options 登录即可访问，且只返回启用页面")
    void options_accessibleForLoginUser() throws Exception {
        String enabledName = "选项页启用-" + suffix();
        long enabledId = createPage(adminToken, enabledName, List.of());
        createPage(adminToken, "选项页停用-" + suffix(), List.of(), 0);

        MvcResult result = mockMvc.perform(get("/api/pages/options")
                        .header("Authorization", bearer(viewerToken)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        List<Long> ids = new ArrayList<>();
        data.forEach(node -> ids.add(node.path("id").asLong()));
        assertThat(ids).contains(enabledId);
        List<String> names = new ArrayList<>();
        data.forEach(node -> names.add(node.path("name").asText()));
        assertThat(names).allMatch(n -> !n.startsWith("选项页停用-"));
    }

    // ------------------------------------------------------------------
    // 辅助方法
    // ------------------------------------------------------------------

    private long createPage(String token, String name, List<Map<String, Object>> components)
            throws Exception {
        return createPage(token, name, components, 1);
    }

    private long createPage(String token, String name, List<Map<String, Object>> components,
                            int status) throws Exception {
        Map<String, Object> body = pageBody(name, components);
        body.put("status", status);
        MvcResult result = mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }

    private Map<String, Object> pageBody(String name, List<Map<String, Object>> components) {
        Map<String, Object> canvas = new LinkedHashMap<>();
        canvas.put("width", 1920);
        canvas.put("height", 1080);
        canvas.put("background", "#0b1a33");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", "测试页面");
        body.put("canvas", canvas);
        body.put("status", 1);
        body.put("components", components);
        return body;
    }

    private Map<String, Object> component(String uid, String compType, String name,
                                          Object props, Object data) {
        Map<String, Object> comp = new LinkedHashMap<>();
        comp.put("uid", uid);
        comp.put("compType", compType);
        comp.put("name", name);
        comp.put("x", 40);
        comp.put("y", 40);
        comp.put("w", 560);
        comp.put("h", 320);
        comp.put("zIndex", 1);
        comp.put("props", props);
        comp.put("data", data);
        return comp;
    }

    private Map<String, Object> barProps(String title) {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("title", title);
        props.put("showLegend", true);
        props.put("showLabel", false);
        props.put("colorScheme", "default");
        props.put("unit", "元");
        return props;
    }

    private Map<String, Object> lineProps(String title) {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("title", title);
        props.put("showLegend", true);
        props.put("smooth", true);
        props.put("area", false);
        return props;
    }

    private Map<String, Object> pieProps(String title) {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("title", title);
        props.put("donut", false);
        props.put("showLabel", true);
        return props;
    }

    private Map<String, Object> tableProps(String title) {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("title", title);
        props.put("stripe", true);
        props.put("pageSize", 10);
        return props;
    }

    private Map<String, Object> textProps(String content) {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("content", content);
        props.put("fontSize", 24);
        props.put("color", "#ffffff");
        props.put("bold", true);
        props.put("align", "center");
        return props;
    }

    private Map<String, Object> imageProps(String url) {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("url", url);
        props.put("fit", "cover");
        return props;
    }

    private Map<String, Object> statProps(String title) {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("title", title);
        props.put("unit", "元");
        props.put("precision", 0);
        return props;
    }

    private Map<String, Object> dataBinding(long datasetId, String dimensionField) {
        Map<String, Object> metric = new LinkedHashMap<>();
        metric.put("field", "amount");
        metric.put("label", "销售额");
        metric.put("agg", "SUM");

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("datasetId", datasetId);
        data.put("dimensionField", dimensionField);
        data.put("metrics", List.of(metric));
        data.put("limit", 100);
        return data;
    }

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("token").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
