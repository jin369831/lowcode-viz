package com.lowcode.viz.module.system;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.module.system.entity.SysLoginLog;
import com.lowcode.viz.module.system.mapper.SysLoginLogMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 登录日志测试：登录成功与失败都应落库，且不记录密码。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LoginLogTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SysLoginLogMapper loginLogMapper;

    @Test
    @DisplayName("登录成功写入一条 status=0 的登录日志")
    void loginSuccess_writesSuccessLog() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("admin", "123456")))
                .andExpect(status().isOk());

        SysLoginLog log = latestLog("admin");
        assertThat(log).isNotNull();
        assertThat(log.getStatus()).isEqualTo(0);
        assertThat(log.getMessage()).isEqualTo("登录成功");
        assertThat(log.getIp()).isNotBlank();
        assertThat(log.getLoginTime()).isNotNull();
    }

    @Test
    @DisplayName("登录失败写入 status=1 的登录日志，且不包含密码")
    void loginFailure_writesFailureLog() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("admin", "wrong-password")))
                .andExpect(status().isUnauthorized());

        List<SysLoginLog> logs = loginLogMapper.selectList(new LambdaQueryWrapper<SysLoginLog>()
                .eq(SysLoginLog::getUsername, "admin")
                .orderByDesc(SysLoginLog::getId));
        assertThat(logs).isNotEmpty();
        SysLoginLog log = logs.get(0);
        assertThat(log.getStatus()).isEqualTo(1);
        assertThat(log.getMessage()).isEqualTo("用户名或密码错误");
        assertThat(log.getMessage()).doesNotContain("wrong-password");
    }

    private SysLoginLog latestLog(String username) {
        List<SysLoginLog> logs = loginLogMapper.selectList(new LambdaQueryWrapper<SysLoginLog>()
                .eq(SysLoginLog::getUsername, username)
                .orderByDesc(SysLoginLog::getId));
        return logs.isEmpty() ? null : logs.get(0);
    }

    private String loginBody(String username, String password) throws Exception {
        return objectMapper.writeValueAsString(java.util.Map.of("username", username, "password", password));
    }
}
