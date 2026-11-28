package com.lowcode.viz.module.share;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 匿名查看端取数授权（P0 四期补强）：
 * 只放行分享快照引用过的数据集，PASSWORD 模式必须携带 X-View-Ticket。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ViewDatasetPreviewTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    private long datasetId;

    private String publicToken;

    private String passwordToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login();
        datasetId = createDataset();
        long pageId = createPublishedPage(datasetId);
        publicToken = createShare(pageId, "PUBLIC", null);
        passwordToken = createShare(pageId, "PASSWORD", "pass1234");
    }

    @Test
    @DisplayName("公开分享可以读取快照引用过的数据集")
    void publicShare_referencedDataset_returnsRows() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/view/" + publicToken + "/datasets/" + datasetId + "/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"params\":{},\"componentUid\":\"c1\"}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("rows")).hasSize(1);
        assertThat(data.path("columns")).hasSize(1);
        assertThat(data.path("rows").get(0)).hasSize(1);
    }

    @Test
    @DisplayName("公开分享读取未引用的数据集返回 403")
    void publicShare_unreferencedDataset_returns403() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/view/" + publicToken + "/datasets/999999/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"params\":{},\"componentUid\":\"c1\"}"))
                .andExpect(status().isForbidden())
                .andReturn();

        assertThat(json(result).path("message").asText()).contains("未引用");
    }

    @Test
    @DisplayName("密码分享未带票据时拒绝取数")
    void passwordShare_withoutTicket_returns401() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/view/" + passwordToken + "/datasets/" + datasetId + "/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"params\":{},\"componentUid\":\"c1\"}"))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertThat(json(result).path("message").asText()).contains("访问密码");
    }

    @Test
    @DisplayName("密码分享校验通过后可读取快照引用过的数据集")
    void passwordShare_withTicket_returnsRows() throws Exception {
        MvcResult verify = mockMvc.perform(post("/api/view/" + passwordToken + "/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"pass1234\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String ticket = json(verify).path("data").path("ticket").asText();

        MvcResult result = mockMvc.perform(post("/api/view/" + passwordToken + "/datasets/" + datasetId + "/preview")
                        .header("X-View-Ticket", ticket)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"params\":{},\"componentUid\":\"c1\"}"))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(json(result).path("data").path("rows")).hasSize(1);
    }

    @Test
    @DisplayName("无效分享 token 返回 404")
    void invalidToken_returns404() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/view/not-a-real-token/datasets/" + datasetId + "/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"params\":{},\"componentUid\":\"c1\"}"))
                .andExpect(status().isNotFound())
                .andReturn();

        assertThat(json(result).path("message").asText()).contains("分享链接不存在或已失效");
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

    private String login() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("token").asText();
    }

    private long createDataset() throws Exception {
        Map<String, Object> datasource = new LinkedHashMap<>();
        datasource.put("name", "查看取数H2-" + suffix());
        datasource.put("type", "H2");
        datasource.put("databaseName", "demo");
        datasource.put("username", "sa");
        datasource.put("password", "sa");
        MvcResult createdDatasource = mockMvc.perform(post("/api/datasources")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(datasource)))
                .andExpect(status().isOk())
                .andReturn();
        long datasourceId = json(createdDatasource).path("data").path("id").asLong();

        Map<String, Object> dataset = new LinkedHashMap<>();
        dataset.put("name", "查看取数集-" + suffix());
        dataset.put("datasourceId", datasourceId);
        dataset.put("sqlText", "select 1 as v");
        dataset.put("status", 1);
        MvcResult createdDataset = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dataset)))
                .andExpect(status().isOk())
                .andReturn();
        return json(createdDataset).path("data").path("id").asLong();
    }

    private long createPublishedPage(long boundDatasetId) throws Exception {
        Map<String, Object> component = new LinkedHashMap<>();
        component.put("uid", "c1");
        component.put("compType", "BAR");
        component.put("name", "柱状图");
        component.put("x", 0);
        component.put("y", 0);
        component.put("w", 600);
        component.put("h", 400);
        component.put("props", Map.of("title", "查看标题"));
        component.put("data", Map.of("datasetId", boundDatasetId,
                "dimensionField", "id",
                "metrics", List.of(Map.of("field", "v", "agg", "SUM"))));

        Map<String, Object> page = new LinkedHashMap<>();
        page.put("name", "查看取数页-" + suffix());
        page.put("canvas", Map.of("width", 1920, "height", 1080));
        page.put("status", 1);
        page.put("components", List.of(component));
        MvcResult created = mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(page)))
                .andExpect(status().isOk())
                .andReturn();
        long pageId = json(created).path("data").path("id").asLong();

        mockMvc.perform(post("/api/pages/" + pageId + "/publish")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"查看取数基线\"}"))
                .andExpect(status().isOk());
        return pageId;
    }

    private String createShare(long pageId, String accessMode, String password) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pageId", pageId);
        body.put("accessMode", accessMode);
        if (password != null) {
            body.put("password", password);
        }
        MvcResult result = mockMvc.perform(post("/api/shares")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("token").asText();
    }
}
