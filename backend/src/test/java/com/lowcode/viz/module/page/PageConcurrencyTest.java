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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 页面乐观锁测试：覆盖版本冲突 409、正常版本递增与不传版本的兼容路径。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PageConcurrencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin");
    }

    @Test
    @DisplayName("旧版本保存返回 409，使用最新版本保存成功后 version+1")
    void staleVersion_returns409_thenFreshVersionSucceeds() throws Exception {
        long pageId = createPage("并发页面-1");

        MvcResult created = mockMvc.perform(get("/api/pages/{id}", pageId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(created).path("data").path("version").asInt()).isZero();

        // 第一次用 version=0 保存成功，版本递增为 1
        MvcResult first = mockMvc.perform(put("/api/pages/{id}", pageId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateBody("并发页面-1-已改", 0))))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(first).path("data").path("version").asInt()).isEqualTo(1);

        // 仍携带旧版本 0：应返回 409 与契约文案
        MvcResult conflict = mockMvc.perform(put("/api/pages/{id}", pageId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateBody("并发页面-1-冲突", 0))))
                .andExpect(status().isConflict())
                .andReturn();
        JsonNode conflictBody = json(conflict);
        assertThat(conflictBody.path("code").asInt()).isEqualTo(409);
        assertThat(conflictBody.path("message").asText()).isEqualTo("页面已被其他人修改，请刷新后重试");
    }

    @Test
    @DisplayName("不传 version 时兼容旧前端，保存成功且不做版本校验")
    void missingVersion_skipsCheck() throws Exception {
        long pageId = createPage("并发页面-2");

        Map<String, Object> body = updateBody("并发页面-2-已改", null);
        MvcResult result = mockMvc.perform(put("/api/pages/{id}", pageId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(result).path("data").path("name").asText()).isEqualTo("并发页面-2-已改");
    }

    private long createPage(String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", "并发测试");
        body.put("canvas", Map.of("width", 1920, "height", 1080));
        body.put("status", 1);
        MvcResult result = mockMvc.perform(post("/api/pages")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }

    private Map<String, Object> updateBody(String name, Integer version) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", "并发测试");
        body.put("canvas", Map.of("width", 1920, "height", 1080));
        body.put("status", 1);
        if (version != null) {
            body.put("version", version);
        }
        return body;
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
}
