package com.lowcode.viz.module.system;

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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 参数配置接口测试：CRUD、键名去重、权限。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ConfigControllerTest {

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
    @DisplayName("参数的增改查删")
    void crud() throws Exception {
        String key = "test.key." + suffix();
        long id = createConfig(key, "测试参数", "value-1");

        MvcResult page = mockMvc.perform(get("/api/system/configs")
                        .header("Authorization", bearer(adminToken))
                        .param("configKey", key))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = json(page).path("data");
        assertThat(data.path("total").asLong()).isEqualTo(1);
        assertThat(data.path("records").get(0).path("configValue").asText()).isEqualTo("value-1");

        mockMvc.perform(put("/api/system/configs/" + id)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                configBody(key, "测试参数-改", "value-2", "BIZ"))))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(json(result).path("data").path("configValue").asText())
                        .isEqualTo("value-2"));

        mockMvc.perform(delete("/api/system/configs/" + id)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        MvcResult afterDelete = mockMvc.perform(get("/api/system/configs")
                        .header("Authorization", bearer(adminToken))
                        .param("configKey", key))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(afterDelete).path("data").path("total").asLong()).isZero();
    }

    @Test
    @DisplayName("重复参数键名返回 400")
    void duplicateKey_rejected() throws Exception {
        String key = "dup.key." + suffix();
        createConfig(key, "重复参数", "1");
        mockMvc.perform(post("/api/system/configs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(configBody(key, "重复参数2", "2", "SYSTEM"))))
                .andExpect(status().isBadRequest())
                .andExpect(result -> assertThat(json(result).path("message").asText())
                        .isEqualTo("参数键名已存在"));
    }

    @Test
    @DisplayName("viewer 无参数管理权限，匿名访问返回 401")
    void permissions_areEnforced() throws Exception {
        mockMvc.perform(get("/api/system/configs")
                        .header("Authorization", bearer(viewerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/system/configs"))
                .andExpect(status().isUnauthorized());
    }

    private long createConfig(String key, String name, String value) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/system/configs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(configBody(key, name, value, "SYSTEM"))))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }

    private Map<String, Object> configBody(String key, String name, String value, String type) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("configName", name);
        body.put("configKey", key);
        body.put("configValue", value);
        body.put("configType", type);
        body.put("remark", "测试配置");
        return body;
    }

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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
}
