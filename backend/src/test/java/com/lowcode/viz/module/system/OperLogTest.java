package com.lowcode.viz.module.system;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.module.system.entity.SysOperLog;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 操作日志测试：@OperLog 切面落库、密码脱敏、操作人信息。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OperLogTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SysOperLogMapper operLogMapper;

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin");
    }

    @Test
    @DisplayName("新增用户后写入操作日志，参数中的密码被脱敏")
    void createUser_writesMaskedOperLog() throws Exception {
        String username = "oplog_" + System.currentTimeMillis();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("nickname", "操作日志用户");
        body.put("password", "Passw0rd!123");
        body.put("email", username + "@example.com");
        body.put("phone", "13800000000");
        body.put("status", 1);
        body.put("roleIds", List.of(3));

        mockMvc.perform(post("/api/system/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());

        SysOperLog log = latestOperLog("新增用户");
        assertThat(log).isNotNull();
        assertThat(log.getTitle()).isEqualTo("新增用户");
        assertThat(log.getBusinessType()).isEqualTo("INSERT");
        assertThat(log.getMethod()).contains("SystemUserController#create");
        assertThat(log.getRequestMethod()).isEqualTo("POST");
        assertThat(log.getRequestUri()).isEqualTo("/api/system/users");
        assertThat(log.getOperName()).isEqualTo("admin");
        assertThat(log.getStatus()).isEqualTo(0);
        assertThat(log.getCostMs()).isNotNull();
        // 密码必须脱敏，且原始明文不得出现在日志中
        assertThat(log.getOperParam()).contains("******");
        assertThat(log.getOperParam()).doesNotContain("Passw0rd!123");
        assertThat(log.getJsonResult()).contains(username);
        assertThat(log.getOperTime()).isNotNull();
    }

    private SysOperLog latestOperLog(String title) {
        List<SysOperLog> logs = operLogMapper.selectList(new LambdaQueryWrapper<SysOperLog>()
                .eq(SysOperLog::getTitle, title)
                .orderByDesc(SysOperLog::getId));
        return logs.isEmpty() ? null : logs.get(0);
    }

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("token").asText();
    }
}
