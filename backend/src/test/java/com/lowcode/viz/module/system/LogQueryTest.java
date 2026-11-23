package com.lowcode.viz.module.system;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.module.system.entity.SysLoginLog;
import com.lowcode.viz.module.system.entity.SysOperLog;
import com.lowcode.viz.module.system.mapper.SysLoginLogMapper;
import com.lowcode.viz.module.system.mapper.SysOperLogMapper;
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
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 日志查询测试：分页、条件过滤、清空与非法时间格式。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LogQueryTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SysLoginLogMapper loginLogMapper;

    @Autowired
    private SysOperLogMapper operLogMapper;

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin");
    }

    @Test
    @DisplayName("登录日志分页、按用户名过滤并可清空")
    void loginLogs_pageFilterAndClear() throws Exception {
        insertLoginLog("alice_" + System.currentTimeMillis(), 0, "登录成功");
        insertLoginLog("bob_" + System.currentTimeMillis(), 1, "用户名或密码错误");

        MvcResult result = mockMvc.perform(get("/api/system/logs/login")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("pageNum", "1")
                        .param("pageSize", "10")
                        .param("username", "alice_"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = json(result).path("data");
        assertThat(data.path("total").asLong()).isEqualTo(1);
        assertThat(data.path("records").get(0).path("username").asText()).startsWith("alice_");
        // 兼容前端：同时返回 records 与 list
        assertThat(data.path("list").isArray()).isTrue();

        // 未来时间窗内无记录
        MvcResult empty = mockMvc.perform(get("/api/system/logs/login")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("beginTime", "2999-01-01 00:00:00"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(empty).path("data").path("total").asLong()).isZero();

        mockMvc.perform(delete("/api/system/logs/login")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        MvcResult afterClear = mockMvc.perform(get("/api/system/logs/login")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(afterClear).path("data").path("total").asLong()).isZero();
    }

    @Test
    @DisplayName("登录日志时间格式非法返回 400")
    void loginLogs_invalidTimeReturns400() throws Exception {
        mockMvc.perform(get("/api/system/logs/login")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("beginTime", "2026/01/01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("操作日志分页、按标题过滤并可清空")
    void operLogs_pageFilterAndClear() throws Exception {
        insertOperLog("测试操作A-" + System.currentTimeMillis());
        insertOperLog("测试操作B-" + System.currentTimeMillis());

        MvcResult result = mockMvc.perform(get("/api/system/logs/oper")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("pageNum", "1")
                        .param("pageSize", "10")
                        .param("title", "测试操作A-"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(result).path("data").path("total").asLong()).isEqualTo(1);

        mockMvc.perform(delete("/api/system/logs/oper")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        MvcResult afterClear = mockMvc.perform(get("/api/system/logs/oper")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(afterClear).path("data").path("total").asLong()).isZero();
    }

    private void insertLoginLog(String username, int status, String message) {
        SysLoginLog log = new SysLoginLog();
        log.setUsername(username);
        log.setIp("127.0.0.1");
        log.setUserAgent("JUnit");
        log.setStatus(status);
        log.setMessage(message);
        log.setLoginTime(LocalDateTime.now());
        loginLogMapper.insert(log);
    }

    private void insertOperLog(String title) {
        SysOperLog log = new SysOperLog();
        log.setTitle(title);
        log.setBusinessType("INSERT");
        log.setMethod("TestController#test");
        log.setRequestMethod("POST");
        log.setRequestUri("/api/test");
        log.setOperName("admin");
        log.setOperIp("127.0.0.1");
        log.setOperParam("{}");
        log.setStatus(0);
        log.setCostMs(5L);
        log.setOperTime(LocalDateTime.now());
        operLogMapper.insert(log);
    }

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("token").asText();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
