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

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 模板分类接口测试：种子分类、CRUD、重名与占用校验、权限。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TemplateCategoryControllerTest {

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
    void list_returnsSeededCategories() throws Exception {
        mockMvc.perform(get("/api/templates/categories").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(4)))
                .andExpect(jsonPath("$.data[*].name", hasItems("数据分析", "运营监控", "销售管理", "其他")));
    }

    @Test
    void createAndUpdateCategory() throws Exception {
        String name = "测试分类" + suffix();
        MvcResult created = mockMvc.perform(post("/api/templates/categories")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"sort\":9}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value(name))
                .andExpect(jsonPath("$.data.status").value(1))
                .andReturn();
        long id = objectMapper.readTree(json(created)).path("data").path("id").asLong();

        mockMvc.perform(put("/api/templates/categories/" + id)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "改\",\"sort\":1,\"status\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value(name + "改"))
                .andExpect(jsonPath("$.data.status").value(0));
    }

    @Test
    void list_returnsTemplateCountPerCategory() throws Exception {
        long categoryId = createCategory(adminToken, "计数分类" + suffix());
        mockMvc.perform(post("/api/templates")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(templateBody("计数模板" + suffix(), categoryId, "TEXT")))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(get("/api/templates/categories")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode categories = objectMapper.readTree(json(result)).path("data");
        long count = -1L;
        for (JsonNode node : categories) {
            if (node.path("id").asLong() == categoryId) {
                count = node.path("templateCount").asLong(-1L);
            }
        }
        // 分类下有 1 个模板，前端据此禁用删除并提示
        org.assertj.core.api.Assertions.assertThat(count).isEqualTo(1L);
    }

    @Test
    void duplicateName_returns400() throws Exception {
        mockMvc.perform(post("/api/templates/categories")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"数据分析\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("分类名称已存在"));
    }

    @Test
    void deleteCategory_withTemplates_returns400_andEmptyCategorySucceeds() throws Exception {
        // 空分类可以删除
        long emptyId = createCategory(adminToken, "空分类" + suffix());
        mockMvc.perform(delete("/api/templates/categories/" + emptyId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        // 有模板的分类不能删除
        long occupiedId = createCategory(adminToken, "占用分类" + suffix());
        mockMvc.perform(post("/api/templates")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(templateBody("分类占用模板" + suffix(), occupiedId, "TEXT")))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/templates/categories/" + occupiedId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("分类下存在模板，无法删除"));
    }

    @Test
    void permissions_categoryManageIsAdminOnly() throws Exception {
        mockMvc.perform(post("/api/templates/categories")
                        .header("Authorization", bearer(designerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + suffix() + "\"}"))
                .andExpect(status().isForbidden());

        // 普通登录用户可浏览分类
        mockMvc.perform(get("/api/templates/categories").header("Authorization", bearer(viewerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(4)));
    }

    private long createCategory(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/templates/categories")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(json(result)).path("data").path("id").asLong();
    }

    /** 最小合法模板：单个 TEXT 组件，无数据集绑定。 */
    private String templateBody(String name, long categoryId, String compType) {
        return "{\"name\":\"" + name + "\",\"type\":\"PAGE\",\"categoryId\":" + categoryId
                + ",\"snapshot\":{\"schemaVersion\":1,\"page\":{\"name\":\"" + name
                + "\",\"canvas\":{\"width\":1920,\"height\":1080}},"
                + "\"components\":[{\"uid\":\"c-1\",\"compType\":\"" + compType
                + "\",\"name\":\"组件\",\"x\":40,\"y\":40,\"w\":400,\"h\":300,\"zIndex\":0,"
                + "\"props\":{},\"data\":null}]}}";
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
