package com.lowcode.viz.datasource;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.common.crypto.AesUtil;
import com.lowcode.viz.datasource.entity.DsDatasource;
import com.lowcode.viz.datasource.mapper.DsDatasourceMapper;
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

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 数据源管理接口测试：CRUD、密码加密存储、连接测试、启停、权限。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DataSourceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DsDatasourceMapper datasourceMapper;

    @Autowired
    private AesUtil aesUtil;

    /** 新增数据源：响应不含密码，库中为密文且可解密还原 */
    @Test
    void createDatasource_passwordEncryptedAndHidden() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        long id = createDatasource(token, "主库", "127.0.0.1", 3306, "lowcode_viz", "secret-pwd");

        DsDatasource saved = datasourceMapper.selectById(id);
        assertThat(saved.getPasswordCipher()).isNotNull();
        assertThat(saved.getPasswordCipher()).isNotEqualTo("secret-pwd");
        assertThat(aesUtil.decrypt(saved.getPasswordCipher())).isEqualTo("secret-pwd");

        mockMvc.perform(get("/api/datasources/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("主库"))
                .andExpect(jsonPath("$.data.type").value("MYSQL"))
                .andExpect(jsonPath("$.data.hasPassword").value(true))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordCipher").doesNotExist());
    }

    /** 分页查询与关键字过滤 */
    @Test
    void pageDatasources_withKeyword() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        createDatasource(token, "报表库", "10.0.0.8", 3306, "report_db", "pwd1");
        createDatasource(token, "业务库", "10.0.0.9", 3306, "biz_db", "pwd2");

        mockMvc.perform(get("/api/datasources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .param("pageNum", "1")
                        .param("pageSize", "10")
                        .param("keyword", "报表"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].name").value("报表库"))
                .andExpect(jsonPath("$.data.pageNum").value(1));
    }

    /** 编辑时不传密码：保留原密文 */
    @Test
    void updateDatasource_withoutPassword_keepsCipher() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        long id = createDatasource(token, "待改库", "127.0.0.1", 3306, "old_db", "keep-pwd");
        String cipherBefore = datasourceMapper.selectById(id).getPasswordCipher();

        Map<String, Object> body = datasourceBody("新库名", "127.0.0.1", 3307, "new_db", "newuser");
        // 密码传空表示不修改，应保留原密文
        body.put("password", "");
        mockMvc.perform(put("/api/datasources/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("新库名"))
                .andExpect(jsonPath("$.data.port").value(3307));

        assertThat(datasourceMapper.selectById(id).getPasswordCipher()).isEqualTo(cipherBefore);
    }

    /** 临时连接测试失败：返回 success=false 与友好提示，不落库 */
    @Test
    void testTemporary_unreachable_returnsSuccessFalse() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        Long before = datasourceMapper.selectCount(new LambdaQueryWrapper<>());

        Map<String, Object> body = new HashMap<>();
        body.put("type", "MYSQL");
        body.put("host", "127.0.0.1");
        body.put("port", 1);
        body.put("databaseName", "nope");
        body.put("username", "nobody");
        body.put("password", "nopwd");
        mockMvc.perform(post("/api/datasources/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(false))
                .andExpect(jsonPath("$.data.message", not(blankOrNullString())))
                .andExpect(jsonPath("$.data.latencyMs").isNumber());

        assertThat(datasourceMapper.selectCount(new LambdaQueryWrapper<>())).isEqualTo(before);
    }

    /** 已保存数据源测试：回写 lastCheckTime / lastCheckOk */
    @Test
    void testSavedDatasource_writesCheckResult() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        long id = createDatasource(token, "不可达库", "127.0.0.1", 1, "nope", "pwd");

        mockMvc.perform(post("/api/datasources/" + id + "/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(false));

        DsDatasource saved = datasourceMapper.selectById(id);
        assertThat(saved.getLastCheckTime()).isNotNull();
        assertThat(saved.getLastCheckOk()).isEqualTo(0);
    }

    /** 启停数据源 */
    @Test
    void updateStatus_success() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        long id = createDatasource(token, "启停库", "127.0.0.1", 3306, "db", "pwd");

        mockMvc.perform(put("/api/datasources/" + id + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/datasources/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.status").value(0));
    }

    /** 删除数据源 */
    @Test
    void deleteDatasource_success() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        long id = createDatasource(token, "待删库", "127.0.0.1", 3306, "db", "pwd");

        mockMvc.perform(delete("/api/datasources/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/datasources/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    /** designer 无 datasource:add 权限：403 */
    @Test
    void designerCreateDatasource_returns403() throws Exception {
        String token = loginAndGetToken("designer", "123456");
        mockMvc.perform(post("/api/datasources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                datasourceBody("设计者库", "127.0.0.1", 3306, "db", "user"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /** 参数校验：名称必填 */
    @Test
    void createDatasource_blankName_returns400() throws Exception {
        String token = loginAndGetToken("admin", "123456");
        mockMvc.perform(post("/api/datasources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                datasourceBody("", "127.0.0.1", 3306, "db", "user"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    /** 未登录：401 */
    @Test
    void anonymousListDatasources_returns401() throws Exception {
        mockMvc.perform(get("/api/datasources"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    // ---------------------------------------------------------------
    // 工具方法
    // ---------------------------------------------------------------

    private Map<String, Object> datasourceBody(String name, String host, int port,
                                               String databaseName, String username) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("type", "MYSQL");
        body.put("host", host);
        body.put("port", port);
        body.put("databaseName", databaseName);
        body.put("username", username);
        body.put("password", "secret-pwd");
        body.put("poolMax", 10);
        body.put("poolTimeout", 30);
        body.put("remark", "自动化测试");
        return body;
    }

    private long createDatasource(String token, String name, String host, int port,
                                  String databaseName, String password) throws Exception {
        Map<String, Object> body = datasourceBody(name, host, port, databaseName, "root");
        body.put("password", password);
        MvcResult result = mockMvc.perform(post("/api/datasources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asLong();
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
