package com.lowcode.viz.module.page;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 页面发布/版本/恢复接口测试（P0 四期）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PageVersionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    private String viewerToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin");
        viewerToken = login("viewer");
    }

    @Test
    @DisplayName("发布生成递增版本号，列表按版本倒序")
    void publish_createsIncrementalVersions() throws Exception {
        long pageId = createPage(adminToken, "版本页-" + suffix(),
                List.of(component("c1", "BAR", 0, 0, 600, 400),
                        component("c2", "TABLE", 0, 400, 600, 400)));

        JsonNode first = publish(pageId, "首次发布");
        JsonNode second = publish(pageId, "二次发布");
        assertThat(first.path("versionNo").asInt()).isEqualTo(1);
        assertThat(second.path("versionNo").asInt()).isEqualTo(2);
        assertThat(second.path("publishedByName").asText()).isNotBlank();

        JsonNode versions = getData("/api/pages/" + pageId + "/versions", adminToken);
        assertThat(versions).hasSize(2);
        assertThat(versions.get(0).path("versionNo").asInt()).isEqualTo(2);
        assertThat(versions.get(1).path("versionNo").asInt()).isEqualTo(1);
        assertThat(versions.get(0).path("remark").asText()).isEqualTo("二次发布");
    }

    @Test
    @DisplayName("无组件页面允许发布，message 提示页面暂无组件")
    void publish_withoutComponents_returnsHint() throws Exception {
        long pageId = createPage(adminToken, "空页面-" + suffix(), List.of());

        MvcResult result = mockMvc.perform(post("/api/pages/" + pageId + "/publish")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"空快照\"}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = json(result);
        assertThat(body.path("message").asText()).isEqualTo("页面暂无组件");
        assertThat(body.path("data").path("versionNo").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("版本详情返回解析后的快照 JSON")
    void versionDetail_returnsSnapshot() throws Exception {
        String name = "详情页-" + suffix();
        long pageId = createPage(adminToken, name,
                List.of(component("c1", "BAR", 0, 0, 600, 400),
                        component("c2", "PIE", 600, 0, 600, 400)));
        long versionId = publish(pageId, "v1").path("id").asLong();

        JsonNode detail = getData("/api/pages/" + pageId + "/versions/" + versionId, adminToken);
        assertThat(detail.path("snapshot").path("page").path("name").asText()).isEqualTo(name);
        assertThat(detail.path("snapshot").path("page").path("canvas").path("width").asInt()).isEqualTo(1920);
        assertThat(detail.path("snapshot").path("components")).hasSize(2);
        assertThat(detail.path("snapshot").path("components").get(0).path("uid").asText()).isEqualTo("c1");
        assertThat(detail.path("snapshot").path("components").get(0).path("props").path("title").asText())
                .isNotBlank();
    }

    @Test
    @DisplayName("恢复版本把快照写回页面与组件")
    void restore_writesSnapshotBack() throws Exception {
        String originalName = "恢复页-" + suffix();
        long pageId = createPage(adminToken, originalName,
                List.of(component("c1", "BAR", 0, 0, 600, 400),
                        component("c2", "LINE", 0, 400, 600, 400)));
        long versionId = publish(pageId, "基线版本").path("id").asLong();

        // 修改页面：改名并只保留一个组件
        Map<String, Object> update = pageBody("改名页-" + suffix(),
                List.of(component("c9", "TEXT", 0, 0, 300, 100)));
        mockMvc.perform(put("/api/pages/" + pageId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(post("/api/pages/" + pageId + "/versions/" + versionId + "/restore")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("name").asText()).isEqualTo(originalName);
        assertThat(data.path("components")).hasSize(2);
        assertThat(data.path("components").get(0).path("uid").asText()).isEqualTo("c1");
    }

    @Test
    @DisplayName("跨页面恢复版本返回 400")
    void restore_crossPageVersion_returns400() throws Exception {
        long pageA = createPage(adminToken, "页A-" + suffix(),
                List.of(component("a1", "BAR", 0, 0, 300, 300)));
        long pageB = createPage(adminToken, "页B-" + suffix(),
                List.of(component("b1", "LINE", 0, 0, 300, 300)));
        long versionOfA = publish(pageA, "A 版本").path("id").asLong();

        MvcResult result = mockMvc.perform(post("/api/pages/" + pageB + "/versions/" + versionOfA + "/restore")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(result).path("message").asText()).contains("版本不存在");
    }

    @Test
    @DisplayName("viewer 无 page:publish 权限，发布返回 403")
    void publish_forbiddenForViewer() throws Exception {
        long pageId = createPage(adminToken, "权限页-" + suffix(),
                List.of(component("c1", "BAR", 0, 0, 300, 300)));

        MvcResult result = mockMvc.perform(post("/api/pages/" + pageId + "/publish")
                        .header("Authorization", bearer(viewerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"越权\"}"))
                .andExpect(status().isForbidden())
                .andReturn();
        assertThat(json(result).path("code").asInt()).isEqualTo(403);
    }

    @Test
    @DisplayName("匿名访问版本列表返回 401")
    void versions_requireLogin() throws Exception {
        long pageId = createPage(adminToken, "匿名页-" + suffix(), List.of());
        MvcResult result = mockMvc.perform(get("/api/pages/" + pageId + "/versions"))
                .andExpect(status().isUnauthorized())
                .andReturn();
        assertThat(json(result).path("code").asInt()).isEqualTo(401);
    }

    // ---------------------------------------------------------------- helpers

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode getData(String url, String token) throws Exception {
        MvcResult result = mockMvc.perform(get(url).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data");
    }

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("token").asText();
    }

    private Map<String, Object> component(String uid, String compType, int x, int y, int w, int h) {
        Map<String, Object> component = new LinkedHashMap<>();
        component.put("uid", uid);
        component.put("compType", compType);
        component.put("name", compType + "组件");
        component.put("x", x);
        component.put("y", y);
        component.put("w", w);
        component.put("h", h);
        component.put("zIndex", 0);
        component.put("props", Map.of("title", "标题-" + uid, "showLegend", true));
        component.put("data", Map.of("datasetId", 1,
                "dimensionField", "region",
                "metrics", List.of(Map.of("field", "amount", "agg", "SUM"))));
        return component;
    }

    private Map<String, Object> pageBody(String name, List<Map<String, Object>> components) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", "发布测试页面");
        body.put("canvas", Map.of("width", 1920, "height", 1080, "background", "#0b1a33"));
        body.put("status", 1);
        body.put("components", components);
        return body;
    }

    private long createPage(String token, String name, List<Map<String, Object>> components) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pageBody(name, components))))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }

    private JsonNode publish(long pageId, String remark) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/pages/" + pageId + "/publish")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"" + remark + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data");
    }
}
