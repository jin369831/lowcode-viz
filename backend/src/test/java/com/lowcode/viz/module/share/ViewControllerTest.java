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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 查看端公开接口测试（P0 四期）：PUBLIC 可直接访问并计数，PASSWORD 需票据，失效链接 404。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ViewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    private long pageId;

    private String publicToken;

    private String passwordToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin");
        pageId = createPublishedPage();
        publicToken = createShare("PUBLIC", null).path("token").asText();
        passwordToken = createShare("PASSWORD", "pass1234").path("token").asText();
    }

    @Test
    @DisplayName("PUBLIC 分享无需登录即可拿到组件并累加访问次数")
    void publicShare_returnsComponentsAndIncrementsCount() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/view/" + publicToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("needPassword").asBoolean()).isFalse();
        assertThat(data.path("page").path("name").asText()).startsWith("查看页-");
        assertThat(data.path("page").path("canvasJson").path("width").asInt()).isEqualTo(1920);
        assertThat(data.path("pageName").asText()).startsWith("查看页-");
        assertThat(data.path("canvas").path("width").asInt()).isEqualTo(1920);
        assertThat(data.path("components")).hasSize(2);
        assertThat(data.path("components").get(0).path("compType").asText()).isEqualTo("BAR");
        assertThat(data.path("snapshotVersion").asInt()).isEqualTo(1);
        assertThat(data.path("id").isMissingNode()).isTrue();

        assertThat(viewCount(publicToken)).isEqualTo(1);
    }

    @Test
    @DisplayName("PASSWORD 分享无票据时只返回 needPassword，不返回组件也不计数")
    void passwordShare_withoutTicket_requiresPassword() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/view/" + passwordToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("needPassword").asBoolean()).isTrue();
        assertThat(data.path("page").path("name").asText()).startsWith("查看页-");
        assertThat(data.path("components").isNull()).isTrue();
        assertThat(viewCount(passwordToken)).isZero();
    }

    @Test
    @DisplayName("错误密码校验返回 400")
    void verify_wrongPassword_returns400() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/view/" + passwordToken + "/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"wrong-pass\"}"))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(result).path("message").asText()).contains("访问密码错误");
    }

    @Test
    @DisplayName("密码校验通过后携带 X-View-Ticket 可获取组件并计数")
    void verify_thenTicket_returnsComponents() throws Exception {
        MvcResult verify = mockMvc.perform(post("/api/view/" + passwordToken + "/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"pass1234\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String ticket = json(verify).path("data").path("ticket").asText();
        assertThat(ticket).isNotBlank();

        MvcResult result = mockMvc.perform(get("/api/view/" + passwordToken)
                        .header("X-View-Ticket", ticket))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("needPassword").asBoolean()).isFalse();
        assertThat(data.path("components")).hasSize(2);
        assertThat(viewCount(passwordToken)).isEqualTo(1);
    }

    @Test
    @DisplayName("无效 token 返回 404")
    void invalidToken_returns404() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/view/not-a-real-token"))
                .andExpect(status().isNotFound())
                .andReturn();
        assertThat(json(result).path("message").asText()).contains("分享链接不存在或已失效");
    }

    @Test
    @DisplayName("停用的分享返回 404")
    void disabledShare_returns404() throws Exception {
        long shareId = shareId(publicToken);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("enabled", 0);
        mockMvc.perform(put("/api/shares/" + shareId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/view/" + publicToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("已过期的分享返回 404")
    void expiredShare_returns404() throws Exception {
        String expiredToken = createShare("PUBLIC", null, "2020-01-01 00:00:00").path("token").asText();
        mockMvc.perform(get("/api/view/" + expiredToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("伪造票据仍提示需要密码")
    void forgedTicket_stillNeedsPassword() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/view/" + passwordToken)
                        .header("X-View-Ticket", "forged-ticket-value"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(result).path("data").path("needPassword").asBoolean()).isTrue();
        assertThat(json(result).path("data").path("components").isNull()).isTrue();
    }

    @Test
    @DisplayName("PUBLIC 分享调用密码校验返回 400")
    void verify_onPublicShare_returns400() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/view/" + publicToken + "/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"pass1234\"}"))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(result).path("message").asText()).contains("无需访问密码");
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

    private Map<String, Object> component(String uid, String compType) {
        Map<String, Object> component = new LinkedHashMap<>();
        component.put("uid", uid);
        component.put("compType", compType);
        component.put("name", compType + "组件");
        component.put("x", 0);
        component.put("y", 0);
        component.put("w", 600);
        component.put("h", 400);
        component.put("props", Map.of("title", "查看标题"));
        component.put("data", Map.of("datasetId", 1,
                "dimensionField", "region",
                "metrics", List.of(Map.of("field", "amount", "agg", "SUM"))));
        return component;
    }

    private long createPublishedPage() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "查看页-" + suffix());
        body.put("description", "查看端测试页面");
        body.put("canvas", Map.of("width", 1920, "height", 1080));
        body.put("status", 1);
        body.put("components", List.of(component("c1", "BAR"), component("c2", "LINE")));
        MvcResult created = mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        long id = json(created).path("data").path("id").asLong();

        mockMvc.perform(post("/api/pages/" + id + "/publish")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"查看基线\"}"))
                .andExpect(status().isOk());
        return id;
    }

    private JsonNode createShare(String accessMode, String password) throws Exception {
        return createShare(accessMode, password, null);
    }

    private JsonNode createShare(String accessMode, String password, String expireAt) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pageId", pageId);
        body.put("accessMode", accessMode);
        if (password != null) {
            body.put("password", password);
        }
        if (expireAt != null) {
            body.put("expireAt", expireAt);
        }
        MvcResult result = mockMvc.perform(post("/api/shares")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data");
    }

    private long shareId(String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/shares")
                        .header("Authorization", bearer(adminToken))
                        .param("pageId", String.valueOf(pageId)))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode node : json(result).path("data").path("records")) {
            if (token.equals(node.path("token").asText())) {
                return node.path("id").asLong();
            }
        }
        throw new IllegalStateException("分享不存在: " + token);
    }

    private long viewCount(String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/shares")
                        .header("Authorization", bearer(adminToken))
                        .param("pageId", String.valueOf(pageId)))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode node : json(result).path("data").path("records")) {
            if (token.equals(node.path("token").asText())) {
                return node.path("viewCount").asLong();
            }
        }
        throw new IllegalStateException("分享不存在: " + token);
    }
}
