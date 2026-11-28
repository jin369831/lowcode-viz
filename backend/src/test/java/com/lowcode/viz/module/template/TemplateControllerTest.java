package com.lowcode.viz.module.template;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 模板市场接口测试：页面沉淀、实例化（含数据集重绑定）、收藏幂等、权限与快照校验。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TemplateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    void fromPage_wholePage_createsPageTemplate() throws Exception {
        long pageId = createPage(adminToken, "沉淀页-" + suffix(), java.util.List.of(
                component("c-bar", "BAR", 40, 40, 560, 320, 0,
                        objectNode().put("title", "销售额"), null),
                component("c-text", "TEXT", 640, 40, 400, 120, 1,
                        objectNode().put("content", "说明文字"), null)));

        long templateId = fromPage(adminToken, pageId, null);

        mockMvc.perform(get("/api/templates/" + templateId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("PAGE"))
                .andExpect(jsonPath("$.data.snapshot.components.length()").value(2))
                .andExpect(jsonPath("$.data.builtin").value(0))
                .andExpect(jsonPath("$.data.status").value(1));
    }

    @Test
    void fromPage_singleComponent_createsComponentTemplate() throws Exception {
        long pageId = createPage(adminToken, "单组件页-" + suffix(), java.util.List.of(
                component("c-bar", "BAR", 40, 40, 560, 320, 0,
                        objectNode().put("title", "销售额"), null),
                component("c-text", "TEXT", 640, 40, 400, 120, 1,
                        objectNode().put("content", "说明文字"), null)));

        long templateId = fromPage(adminToken, pageId, "c-text");

        mockMvc.perform(get("/api/templates/" + templateId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("COMPONENT"))
                .andExpect(jsonPath("$.data.snapshot.components.length()").value(1))
                .andExpect(jsonPath("$.data.snapshot.components[0].uid").value("c-text"));
    }

    @Test
    void instantiate_createsDraftPageAndPreservesComponents() throws Exception {
        long pageId = createPage(adminToken, "实例来源-" + suffix(), java.util.List.of(
                component("c-bar", "BAR", 40, 60, 560, 320, 0,
                        objectNode().put("title", "销售额"), null),
                component("c-text", "TEXT", 640, 60, 400, 120, 1,
                        objectNode().put("content", "说明文字"), null)));
        long templateId = fromPage(adminToken, pageId, null);

        MvcResult result = mockMvc.perform(post("/api/templates/" + templateId + "/instantiate")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"实例化页面" + suffix() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unresolvedBindings.length()").value(0))
                .andReturn();
        long newPageId = objectMapper.readTree(json(result)).path("data").path("pageId").asLong();

        mockMvc.perform(get("/api/pages/" + newPageId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(0))
                .andExpect(jsonPath("$.data.version").value(0))
                .andExpect(jsonPath("$.data.components.length()").value(2))
                .andExpect(jsonPath("$.data.components[0].uid").value("c-bar"))
                .andExpect(jsonPath("$.data.components[0].x").value(40))
                .andExpect(jsonPath("$.data.components[0].y").value(60))
                .andExpect(jsonPath("$.data.components[0].props.title").value("销售额"));
    }

    @Test
    void instantiate_incrementsUseCount() throws Exception {
        long pageId = createPage(adminToken, "计数来源-" + suffix(), java.util.List.of(
                component("c-text", "TEXT", 40, 40, 300, 100, 0,
                        objectNode().put("content", "hi"), null)));
        long templateId = fromPage(adminToken, pageId, null);

        instantiate(templateId, null);
        instantiate(templateId, null);

        mockMvc.perform(get("/api/templates/" + templateId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.useCount").value(2));
    }

    @Test
    void instantiate_rebindsDatasetByNameAndDatasourceType() throws Exception {
        long datasourceId = createH2Datasource();
        long datasetId = createDataset("订单明细-" + suffix(), datasourceId);
        long pageId = createPage(adminToken, "绑定页-" + suffix(), java.util.List.of(
                boundBarComponent("c-bar", datasetId)));

        long templateId = fromPage(adminToken, pageId, null);
        mockMvc.perform(get("/api/templates/" + templateId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.datasets.length()").value(1))
                .andExpect(jsonPath("$.data.datasets[0].datasetId").value(datasetId))
                .andExpect(jsonPath("$.data.datasets[0].datasourceType").value("H2"));

        long newPageId = instantiate(templateId, "重绑页面" + suffix());
        JsonNode page = getPage(newPageId);
        assertThat(page.path("data").path("components").get(0).path("data").path("datasetId").asLong())
                .isEqualTo(datasetId);
    }

    @Test
    void instantiate_datasetRenamed_returnsUnresolvedBinding() throws Exception {
        long datasourceId = createH2Datasource();
        String originalName = "待改名数据集-" + suffix();
        long datasetId = createDataset(originalName, datasourceId);
        long pageId = createPage(adminToken, "失效绑定页-" + suffix(), java.util.List.of(
                boundBarComponent("c-bar", datasetId)));
        long templateId = fromPage(adminToken, pageId, null);

        mockMvc.perform(put("/api/datasets/" + datasetId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"改名后-" + suffix() + "\",\"datasourceId\":" + datasourceId
                                + ",\"sqlText\":\"select 1 as id, 2 as amount\"}"))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(post("/api/templates/" + templateId + "/instantiate")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"未绑定页面" + suffix() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unresolvedBindings.length()").value(1))
                .andExpect(jsonPath("$.data.unresolvedBindings[0].uid").value("c-bar"))
                .andExpect(jsonPath("$.data.unresolvedBindings[0].datasetName").value(originalName))
                .andReturn();

        long newPageId = objectMapper.readTree(json(result)).path("data").path("pageId").asLong();
        JsonNode page = getPage(newPageId);
        JsonNode data = page.path("data").path("components").get(0).path("data");
        assertThat(data.path("datasetId").isNull()).isTrue();
    }

    @Test
    void instantiate_invalidSnapshot_returns400() throws Exception {
        // 未知组件类型
        mockMvc.perform(post("/api/templates")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(directTemplateBody("非法类型" + suffix(), "RADAR", 40, 40, 400, 300)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("模板快照校验失败")))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("RADAR")));

        // 组件越界
        mockMvc.perform(post("/api/templates")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(directTemplateBody("越界" + suffix(), "BAR", 1900, 40, 500, 300)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("宽度超出画布范围")));
    }

    @Test
    void favorite_isIdempotent() throws Exception {
        long templateId = createDirectTemplate(adminToken, "收藏目标" + suffix());

        mockMvc.perform(post("/api/templates/" + templateId + "/favorite").header("Authorization", bearer(viewerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.favorite").value(true))
                .andExpect(jsonPath("$.data.favorites").value(1));
        mockMvc.perform(post("/api/templates/" + templateId + "/favorite").header("Authorization", bearer(viewerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.favorites").value(1));

        mockMvc.perform(delete("/api/templates/" + templateId + "/favorite").header("Authorization", bearer(viewerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.favorite").value(false))
                .andExpect(jsonPath("$.data.favorites").value(0));
        mockMvc.perform(delete("/api/templates/" + templateId + "/favorite").header("Authorization", bearer(viewerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.favorites").value(0));
    }

    @Test
    void permissions_foreignTemplateIsForbidden() throws Exception {
        long adminTemplateId = createDirectTemplate(adminToken, "管理员模板" + suffix());

        mockMvc.perform(put("/api/templates/" + adminTemplateId)
                        .header("Authorization", bearer(designerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"越权改名\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("只能操作自己创建的模板"));

        mockMvc.perform(delete("/api/templates/" + adminTemplateId).header("Authorization", bearer(designerToken)))
                .andExpect(status().isForbidden());

        // 自己的模板可以改删
        long designerTemplateId = createDirectTemplate(designerToken, "设计师模板" + suffix());
        mockMvc.perform(put("/api/templates/" + designerTemplateId)
                        .header("Authorization", bearer(designerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"设计师模板改名\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("设计师模板改名"));
        mockMvc.perform(delete("/api/templates/" + designerTemplateId).header("Authorization", bearer(designerToken)))
                .andExpect(status().isOk());
    }

    @Test
    void malformedJsonBody_returns400InsteadOf500() throws Exception {
        mockMvc.perform(post("/api/templates/from-page/1")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tags\":[\"a\",\"b\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void unsupportedHttpMethod_returns405InsteadOf500() throws Exception {
        // from-page 只支持 POST，用 GET 访问应返回 405 而不是兜底 500
        mockMvc.perform(get("/api/templates/from-page/1").header("Authorization", bearer(adminToken)))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value(405))
                .andExpect(jsonPath("$.message").value("请求方法不支持：GET"));
    }

    @Test
    void builtinTemplate_canOnlyBeDeletedByAdmin() throws Exception {
        long builtinId = firstBuiltinTemplateId();
        mockMvc.perform(delete("/api/templates/" + builtinId).header("Authorization", bearer(designerToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("内置模板仅管理员可操作"));

        mockMvc.perform(delete("/api/templates/" + builtinId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
    }

    @Test
    void viewerCannotCreate_andListSupportsFilters() throws Exception {
        mockMvc.perform(post("/api/templates")
                        .header("Authorization", bearer(viewerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(directTemplateBody("查看者模板" + suffix(), "TEXT", 40, 40, 300, 100)))
                .andExpect(status().isForbidden());

        String keyword = "筛选模板" + suffix();
        long templateId = createDirectTemplate(adminToken, keyword);
        mockMvc.perform(post("/api/templates/" + templateId + "/favorite").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/templates").header("Authorization", bearer(adminToken))
                        .param("keyword", keyword).param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list.length()").value(1));

        mockMvc.perform(get("/api/templates").header("Authorization", bearer(adminToken))
                        .param("keyword", keyword).param("favorite", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(get("/api/templates").header("Authorization", bearer(designerToken))
                        .param("keyword", keyword).param("onlyMine", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private long createPage(String token, String name, java.util.List<com.fasterxml.jackson.databind.node.ObjectNode> components)
            throws Exception {
        com.fasterxml.jackson.databind.node.ObjectNode body = objectMapper.createObjectNode();
        body.put("name", name);
        com.fasterxml.jackson.databind.node.ObjectNode canvas = objectMapper.createObjectNode();
        canvas.put("width", 1920);
        canvas.put("height", 1080);
        canvas.put("background", "#0b1a33");
        body.set("canvas", canvas);
        com.fasterxml.jackson.databind.node.ArrayNode array = objectMapper.createArrayNode();
        components.forEach(array::add);
        body.set("components", array);
        MvcResult result = mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(json(result)).path("data").path("id").asLong();
    }

    private com.fasterxml.jackson.databind.node.ObjectNode component(String uid, String type, int x, int y,
                                                                    int w, int h, int z,
                                                                    com.fasterxml.jackson.databind.node.ObjectNode props,
                                                                    JsonNode data) {
        com.fasterxml.jackson.databind.node.ObjectNode node = objectMapper.createObjectNode();
        node.put("uid", uid);
        node.put("compType", type);
        node.put("name", uid + "组件");
        node.put("x", x);
        node.put("y", y);
        node.put("w", w);
        node.put("h", h);
        node.put("zIndex", z);
        node.set("props", props == null ? objectMapper.createObjectNode() : props);
        if (data == null) {
            node.putNull("data");
        } else {
            node.set("data", data);
        }
        return node;
    }

    private com.fasterxml.jackson.databind.node.ObjectNode boundBarComponent(String uid, long datasetId) {
        com.fasterxml.jackson.databind.node.ObjectNode data = objectMapper.createObjectNode();
        data.put("datasetId", datasetId);
        data.put("dimensionField", "id");
        com.fasterxml.jackson.databind.node.ArrayNode metrics = objectMapper.createArrayNode();
        com.fasterxml.jackson.databind.node.ObjectNode metric = objectMapper.createObjectNode();
        metric.put("field", "amount");
        metric.put("agg", "SUM");
        metrics.add(metric);
        data.set("metrics", metrics);
        return component(uid, "BAR", 40, 40, 560, 320, 0,
                objectNode().put("title", "订单金额"), data);
    }

    private com.fasterxml.jackson.databind.node.ObjectNode objectNode() {
        return objectMapper.createObjectNode();
    }

    private long fromPage(String token, long pageId, String componentUid) throws Exception {
        com.fasterxml.jackson.databind.node.ObjectNode body = objectMapper.createObjectNode();
        body.put("name", "页面模板" + suffix());
        if (componentUid != null) {
            body.put("componentUid", componentUid);
        }
        MvcResult result = mockMvc.perform(post("/api/templates/from-page/" + pageId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(json(result)).path("data").path("id").asLong();
    }

    private long createDirectTemplate(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/templates")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(directTemplateBody(name, "TEXT", 40, 40, 300, 100)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(json(result)).path("data").path("id").asLong();
    }

    private String directTemplateBody(String name, String compType, int x, int y, int w, int h) {
        return "{\"name\":\"" + name + "\",\"type\":\"PAGE\","
                + "\"description\":\"测试模板\",\"tags\":\"测试\","
                + "\"snapshot\":{\"schemaVersion\":1,\"page\":{\"name\":\"" + name
                + "\",\"canvas\":{\"width\":1920,\"height\":1080,\"background\":\"#0b1a33\"}},"
                + "\"components\":[{\"uid\":\"c-1\",\"compType\":\"" + compType
                + "\",\"name\":\"组件\",\"x\":" + x + ",\"y\":" + y + ",\"w\":" + w + ",\"h\":" + h
                + ",\"zIndex\":0,\"props\":{},\"data\":null}]}}";
    }

    private long instantiate(long templateId, String name) throws Exception {
        String body = name == null ? "{}" : "{\"name\":\"" + name + "\"}";
        MvcResult result = mockMvc.perform(post("/api/templates/" + templateId + "/instantiate")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(json(result)).path("data").path("pageId").asLong();
    }

    private JsonNode getPage(long pageId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/pages/" + pageId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(json(result));
    }

    private long createH2Datasource() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/datasources")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"模板数据源" + suffix() + "\",\"type\":\"H2\","
                                + "\"databaseName\":\"tpl_" + suffix() + "\",\"username\":\"sa\",\"password\":\"\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(json(result)).path("data").path("id").asLong();
    }

    private long createDataset(String name, long datasourceId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"datasourceId\":" + datasourceId
                                + ",\"sqlText\":\"select 1 as id, 2 as amount\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(json(result)).path("data").path("id").asLong();
    }

    private long firstBuiltinTemplateId() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/templates").header("Authorization", bearer(adminToken))
                        .param("pageNum", "1").param("pageSize", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(3)))
                .andReturn();
        JsonNode records = objectMapper.readTree(json(result)).path("data").path("records");
        for (JsonNode record : records) {
            if (record.path("builtin").asInt() == 1) {
                return record.path("id").asLong();
            }
        }
        throw new AssertionError("未找到内置模板种子");
    }

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(json(result)).path("data").path("token").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String json(MvcResult result) throws Exception {
        return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    private String suffix() {
        return java.util.UUID.randomUUID().toString().substring(0, 8);
    }
}
