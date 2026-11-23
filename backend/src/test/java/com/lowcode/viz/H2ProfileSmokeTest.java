package com.lowcode.viz;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 以 h2 配置（即本地 mvn spring-boot:run -Dspring-boot.run.profiles=h2 的运行形态）启动上下文，
 * 校验两类曾经只在“运行态”才暴露的缺陷：
 * <ol>
 *   <li>H2 建库脚本与种子数据必须随主资源打包，启动后 admin/123456 可直接登录；</li>
 *   <li>Knife4j 与 springdoc 版本必须匹配，/v3/api-docs 能正常生成文档。</li>
 * </ol>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class H2ProfileSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    /** H2 运行配置下种子账号可登录，返回 token */
    @Test
    void seededAdminCanLoginWithH2Profile() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.token", not(blankOrNullString())))
                .andExpect(jsonPath("$.data.userInfo.roles[0]").value("ADMIN"));
    }

    /** 接口文档可生成，包含认证与数据源接口 */
    @Test
    void apiDocsAreAvailable() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/auth/login']").exists())
                .andExpect(jsonPath("$.paths['/api/datasources']").exists());
    }
}
