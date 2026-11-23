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
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 菜单与角色授权接口测试：菜单树、授权查询/保存、父节点补全、内置角色保护、权限。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MenuControllerTest {

    private static final long VIEWER_ROLE_ID = 3L;

    private static final long ADMIN_ROLE_ID = 1L;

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
    @DisplayName("菜单树返回嵌套结构，包含系统管理与新增按钮权限")
    void tree_returnsNestedNodes() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/system/menus")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = json(result).path("data");
        assertThat(data.isArray()).isTrue();
        assertThat(data).isNotEmpty();

        List<Long> ids = new ArrayList<>();
        collectIds(data, ids);
        assertThat(ids).contains(6L, 9L, 34L, 38L, 39L);

        JsonNode systemMenu = findNode(data, 6L);
        assertThat(systemMenu).isNotNull();
        assertThat(systemMenu.path("type").asText()).isEqualTo("M");
        List<Long> childIds = new ArrayList<>();
        systemMenu.path("children").forEach(child -> childIds.add(child.path("id").asLong()));
        assertThat(childIds).contains(9L, 38L);

        JsonNode configAddButton = findNode(data, 39L);
        assertThat(configAddButton).isNotNull();
        assertThat(configAddButton.path("permission").asText()).isEqualTo("system:config:add");
        assertThat(configAddButton.path("type").asText()).isEqualTo("BUTTON");
    }

    @Test
    @DisplayName("角色菜单授权：保存后自动补全父节点，重新登录即可访问对应接口")
    void roleMenus_updateAndTakeEffect() throws Exception {
        // 初始：viewer 只有工作台与页面菜单
        MvcResult before = mockMvc.perform(get("/api/system/roles/" + VIEWER_ROLE_ID + "/menus")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(before).path("data")).isNotEmpty();

        // 授予「操作日志」菜单（id=9），父菜单 6 应自动补全
        mockMvc.perform(put("/api/system/roles/" + VIEWER_ROLE_ID + "/menus")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuIds\":[9]}"))
                .andExpect(status().isOk());

        MvcResult after = mockMvc.perform(get("/api/system/roles/" + VIEWER_ROLE_ID + "/menus")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        List<Long> granted = new ArrayList<>();
        json(after).path("data").forEach(node -> granted.add(node.asLong()));
        assertThat(granted).containsExactly(6L, 9L);

        // 重新登录后 viewer 获得 system:log:list
        String refreshed = login("viewer");
        mockMvc.perform(get("/api/system/logs/login")
                        .header("Authorization", bearer(refreshed)))
                .andExpect(status().isOk());

        // 清空授权
        mockMvc.perform(put("/api/system/roles/" + VIEWER_ROLE_ID + "/menus")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuIds\":[]}"))
                .andExpect(status().isOk());
        MvcResult cleared = mockMvc.perform(get("/api/system/roles/" + VIEWER_ROLE_ID + "/menus")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(cleared).path("data")).isEmpty();
    }

    @Test
    @DisplayName("内置 ADMIN 角色不允许修改菜单授权")
    void adminRoleUpdate_rejected() throws Exception {
        mockMvc.perform(put("/api/system/roles/" + ADMIN_ROLE_ID + "/menus")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuIds\":[1]}"))
                .andExpect(status().isBadRequest())
                .andExpect(result -> assertThat(json(result).path("message").asText())
                        .isEqualTo("内置管理员角色拥有全部权限"));
    }

    @Test
    @DisplayName("viewer 无法访问菜单树，匿名返回 401")
    void permissions_areEnforced() throws Exception {
        mockMvc.perform(get("/api/system/menus")
                        .header("Authorization", bearer(viewerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/system/menus"))
                .andExpect(status().isUnauthorized());
    }

    private void collectIds(JsonNode nodes, List<Long> ids) {
        for (JsonNode node : nodes) {
            ids.add(node.path("id").asLong());
            collectIds(node.path("children"), ids);
        }
    }

    private JsonNode findNode(JsonNode nodes, long id) {
        for (JsonNode node : nodes) {
            if (node.path("id").asLong() == id) {
                return node;
            }
            JsonNode found = findNode(node.path("children"), id);
            if (found != null) {
                return found;
            }
        }
        return null;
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
