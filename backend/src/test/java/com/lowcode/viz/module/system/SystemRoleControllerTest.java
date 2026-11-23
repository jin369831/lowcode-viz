package com.lowcode.viz.module.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 系统角色接口测试：列表、选项、增改删、内置角色保护、被引用保护。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SystemRoleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /** 全量角色列表包含三个内置角色，builtin=true */
    @Test
    void listRoles_containsBuiltinRoles() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(get("/api/system/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", greaterThanOrEqualTo(3)))
                .andExpect(jsonPath("$.data[*].code", hasItem("ADMIN")))
                .andExpect(jsonPath("$.data[*].code", hasItem("DESIGNER")))
                .andExpect(jsonPath("$.data[*].code", hasItem("VIEWER")))
                .andExpect(jsonPath("$.data[?(@.code == 'ADMIN')].builtin", hasItem(true)));
    }

    /** 角色选项：任何登录用户都可访问，仅返回 id/code/name */
    @Test
    void roleOptions_viewerCanAccess() throws Exception {
        String token = loginAndGetToken("viewer", "123456");
        mockMvc.perform(get("/api/system/roles/options").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].code", hasItem("ADMIN")))
                .andExpect(jsonPath("$.data[0].description").doesNotExist());
    }

    /** 新增角色成功 */
    @Test
    void createRole_success() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(post("/api/system/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "TESTER",
                                "name", "测试角色",
                                "description", "自动化测试创建"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("TESTER"))
                .andExpect(jsonPath("$.data.builtin").value(false))
                .andExpect(jsonPath("$.data.status").value(1));
    }

    /** 角色编码重复：400 */
    @Test
    void createRole_duplicateCode_returns400() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(post("/api/system/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "ADMIN",
                                "name", "重复编码"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("角色编码已存在"));
    }

    /** 编辑角色名称与描述 */
    @Test
    void updateRole_success() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(put("/api/system/roles/2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "设计者",
                                "description", "负责页面设计",
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("设计者"))
                .andExpect(jsonPath("$.data.code").value("DESIGNER"));
    }

    /** 删除内置角色：400 */
    @Test
    void deleteBuiltinRole_returns400() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(delete("/api/system/roles/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("内置角色不允许删除"));
    }

    /** 删除仍被用户引用的角色：400（非内置角色） */
    @Test
    void deleteReferencedRole_returns400() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        MvcResult created = mockMvc.perform(post("/api/system/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "REF_ROLE",
                                "name", "被引用角色"))))
                .andExpect(status().isOk())
                .andReturn();
        long roleId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 把 viewer 的角色改成该角色，制造引用关系
        mockMvc.perform(put("/api/system/users/3")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nickname", "查看者",
                                "status", 1,
                                "roleIds", List.of(roleId)))))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/system/roles/" + roleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("角色已被用户引用，无法删除"));
    }

    /** 删除新建角色成功 */
    @Test
    void deleteCreatedRole_success() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        MvcResult created = mockMvc.perform(post("/api/system/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "TEMP_ROLE",
                                "name", "临时角色"))))
                .andExpect(status().isOk())
                .andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(delete("/api/system/roles/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    /** viewer 无 system:role:list 权限：403 */
    @Test
    void viewerListRoles_returns403() throws Exception {
        String token = loginAndGetToken("viewer", "123456");
        mockMvc.perform(get("/api/system/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
        return data.path("token").asText();
    }
}
