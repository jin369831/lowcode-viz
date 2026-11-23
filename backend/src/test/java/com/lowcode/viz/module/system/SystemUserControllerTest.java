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

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 系统用户接口测试：分页查询、新增、编辑、删除、重置密码、启停、权限控制。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SystemUserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /** 分页查询：返回契约结构 records/total/pageNum/pageSize，包含 admin 且不返回密码 */
    @Test
    void pageUsers_returnsPagedDataWithoutPassword() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(get("/api/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .param("pageNum", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total", greaterThanOrEqualTo(3)))
                .andExpect(jsonPath("$.data.pageNum").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(10))
                .andExpect(jsonPath("$.data.records[*].username", hasItem("admin")))
                .andExpect(jsonPath("$.data.records[0].password").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].roles").isArray());
    }

    /** 关键字搜索 */
    @Test
    void pageUsers_withKeyword_filtersByUsername() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(get("/api/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .param("keyword", "designer"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].username").value("designer"));
    }

    /** 新增用户成功，并可通过新账号登录 */
    @Test
    void createUser_success_andCanLogin() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        String body = objectMapper.writeValueAsString(Map.of(
                "username", "tester_created",
                "password", "tester123",
                "nickname", "测试用户",
                "email", "tester@example.com",
                "roleIds", List.of(3)));
        mockMvc.perform(post("/api/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("tester_created"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.roles[0].code").value("VIEWER"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "tester_created", "password", "tester123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userInfo.roles", hasItem("VIEWER")));
    }

    /** 用户名重复：400 */
    @Test
    void createUser_duplicateUsername_returns400() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        String body = objectMapper.writeValueAsString(Map.of(
                "username", "admin",
                "password", "123456",
                "nickname", "重复用户"));
        mockMvc.perform(post("/api/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("用户名已存在"));
    }

    /** 编辑用户：昵称与角色生效 */
    @Test
    void updateUser_success() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        String body = objectMapper.writeValueAsString(Map.of(
                "nickname", "查看者改名",
                "email", "viewer2@example.com",
                "phone", "13800000000",
                "status", 1,
                "roleIds", List.of(2)));
        mockMvc.perform(put("/api/system/users/3")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value("查看者改名"))
                .andExpect(jsonPath("$.data.roles[0].code").value("DESIGNER"));
    }

    /** 禁用自己：400 */
    @Test
    void disableSelf_returns400() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(put("/api/system/users/1/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("不能禁用当前登录用户"));
    }

    /** 删除自己：400 */
    @Test
    void deleteSelf_returns400() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(delete("/api/system/users/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("不能删除当前登录用户"));
    }

    /** 重置密码后可用新密码登录 */
    @Test
    void resetPassword_success() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(put("/api/system/users/3/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"viewer-reset-123\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "viewer", "password", "viewer-reset-123"))))
                .andExpect(status().isOk());
    }

    /** 无 system:user:list 权限的角色：403 */
    @Test
    void viewerAccessUserList_returns403() throws Exception {
        String token = loginAndGetToken("viewer", "123456");
        mockMvc.perform(get("/api/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /** 未登录：401 */
    @Test
    void anonymousAccessUserList_returns401() throws Exception {
        mockMvc.perform(get("/api/system/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    // ---------------------------------------------------------------
    // 工具方法
    // ---------------------------------------------------------------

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
