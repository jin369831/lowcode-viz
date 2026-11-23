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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 页面分享链接接口测试（P0 四期）：CRUD、默认版本选择、密码掩码与权限。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ShareControllerTest {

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
    @DisplayName("新建公开分享默认使用最新发布版本，token 为 32 位随机串")
    void create_usesLatestVersion() throws Exception {
        long pageId = createPublishedPage();
        JsonNode data = createShare(pageId, "PUBLIC", null, null);
        assertThat(data.path("token").asText()).hasSize(32);
        assertThat(data.path("accessMode").asText()).isEqualTo("PUBLIC");
        assertThat(data.path("hasPassword").asBoolean()).isFalse();
        assertThat(data.path("versionNo").asInt()).isEqualTo(1);
        assertThat(data.path("enabled").asInt()).isEqualTo(1);
        assertThat(data.path("viewCount").asLong()).isZero();
    }

    @Test
    @DisplayName("未发布页面创建分享返回 400 请先发布页面")
    void create_beforePublish_returns400() throws Exception {
        long pageId = createPage("未发布页-" + suffix(), List.of(component("c1", "BAR")));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pageId", pageId);
        body.put("accessMode", "PUBLIC");

        MvcResult result = mockMvc.perform(post("/api/shares")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(result).path("message").asText()).contains("请先发布页面");
    }

    @Test
    @DisplayName("PASSWORD 模式只回显 hasPassword，密码不足 4 位返回 400")
    void create_passwordMode_masksPassword() throws Exception {
        long pageId = createPublishedPage();

        JsonNode data = createShare(pageId, "PASSWORD", "pass1234", null);
        assertThat(data.path("accessMode").asText()).isEqualTo("PASSWORD");
        assertThat(data.path("hasPassword").asBoolean()).isTrue();
        assertThat(data.toString()).doesNotContain("pass1234");

        Map<String, Object> body = shareBody(pageId, "PASSWORD", "123", null);
        MvcResult result = mockMvc.perform(post("/api/shares")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(result).path("message").asText()).contains("4-32");
    }

    @Test
    @DisplayName("分享列表按 pageId 过滤")
    void list_filtersByPageId() throws Exception {
        long pageA = createPublishedPage();
        long pageB = createPublishedPage();
        long shareA = createShare(pageA, "PUBLIC", null, null).path("id").asLong();
        createShare(pageB, "PUBLIC", null, null);

        MvcResult result = mockMvc.perform(get("/api/shares")
                        .header("Authorization", bearer(adminToken))
                        .param("pageId", String.valueOf(pageA)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode records = json(result).path("data").path("records");
        List<Long> ids = new ArrayList<>();
        records.forEach(node -> ids.add(node.path("id").asLong()));
        assertThat(ids).containsExactly(shareA);
        assertThat(records.get(0).path("versionNo").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("修改分享可停用，切换 PUBLIC 后清除密码")
    void update_togglesEnabledAndMode() throws Exception {
        long pageId = createPublishedPage();
        long shareId = createShare(pageId, "PASSWORD", "pass1234", null).path("id").asLong();

        Map<String, Object> disable = new LinkedHashMap<>();
        disable.put("enabled", 0);
        MvcResult disabled = mockMvc.perform(put("/api/shares/" + shareId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disable)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(disabled).path("data").path("enabled").asInt()).isZero();
        assertThat(json(disabled).path("data").path("hasPassword").asBoolean()).isTrue();

        Map<String, Object> toPublic = new LinkedHashMap<>();
        toPublic.put("accessMode", "PUBLIC");
        MvcResult publicResult = mockMvc.perform(put("/api/shares/" + shareId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(toPublic)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(publicResult).path("data").path("accessMode").asText()).isEqualTo("PUBLIC");
        assertThat(json(publicResult).path("data").path("hasPassword").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("删除分享后列表不再返回")
    void delete_removesShare() throws Exception {
        long pageId = createPublishedPage();
        long shareId = createShare(pageId, "PUBLIC", null, null).path("id").asLong();

        mockMvc.perform(delete("/api/shares/" + shareId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(get("/api/shares")
                        .header("Authorization", bearer(adminToken))
                        .param("pageId", String.valueOf(pageId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(result).path("data").path("total").asLong()).isZero();
    }

    @Test
    @DisplayName("viewer 无 share 权限，访问分享列表返回 403")
    void list_forbiddenForViewer() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/shares")
                        .header("Authorization", bearer(viewerToken)))
                .andExpect(status().isForbidden())
                .andReturn();
        assertThat(json(result).path("code").asInt()).isEqualTo(403);
    }

    @Test
    @DisplayName("匿名访问分享列表返回 401")
    void list_requiresLogin() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/shares"))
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

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("token").asText();
    }

    private long createPage(String name, List<Map<String, Object>> components) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", "分享测试页面");
        body.put("canvas", Map.of("width", 1920, "height", 1080));
        body.put("status", 1);
        body.put("components", components);
        MvcResult result = mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }

    /** 创建页面并发布一次，返回页面 id */
    private long createPublishedPage() throws Exception {
        long pageId = createPage("分享页-" + suffix(), List.of(component("c1", "BAR")));
        mockMvc.perform(post("/api/pages/" + pageId + "/publish")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"分享基线\"}"))
                .andExpect(status().isOk());
        return pageId;
    }

    private Map<String, Object> component(String uid, String compType) {
        Map<String, Object> component = new LinkedHashMap<>();
        component.put("uid", uid);
        component.put("compType", compType);
        component.put("name", compType + "组件");
        component.put("x", 0);
        component.put("y", 0);
        component.put("w", 600);
        component.put("h", 400);
        component.put("props", Map.of("title", "标题"));
        component.put("data", Map.of());
        return component;
    }

    private Map<String, Object> shareBody(long pageId, String accessMode, String password, String expireAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pageId", pageId);
        body.put("accessMode", accessMode);
        if (password != null) {
            body.put("password", password);
        }
        if (expireAt != null) {
            body.put("expireAt", expireAt);
        }
        return body;
    }

    private JsonNode createShare(long pageId, String accessMode, String password, String expireAt) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/shares")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                shareBody(pageId, accessMode, password, expireAt))))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data");
    }
}
