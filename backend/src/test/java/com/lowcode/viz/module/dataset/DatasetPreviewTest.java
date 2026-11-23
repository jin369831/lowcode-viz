package com.lowcode.viz.module.dataset;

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
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 数据集预览测试：真实 H2 内存库、列类型、参数绑定、必填校验、200 行截断与权限。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DatasetPreviewTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    private String viewerToken;

    private long datasourceId;

    private String databaseName;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin");
        viewerToken = login("viewer");
        databaseName = "ds_preview_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);

        // 直接创建 H2 内存库并准备测试数据（与 Spring 测试库隔离）
        try (Connection connection = DriverManager.getConnection(
                "jdbc:h2:mem:" + databaseName + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("create table t_user("
                    + "id bigint primary key, name varchar(64), amount decimal(10,2), created_at date)");
            statement.execute("insert into t_user values "
                    + "(1, '张三', 100.50, date '2026-01-01'),"
                    + "(2, '李四', 200.00, date '2026-01-02'),"
                    + "(3, '王五', 300.25, date '2026-01-03')");
        }
        datasourceId = createH2Datasource();
    }

    @Test
    @DisplayName("即时预览返回列定义、行数据、耗时，且未截断")
    void previewTemporary_returnsColumnsAndRows() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/datasets/preview")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(previewRequest(
                                "select id, name, amount, created_at from t_user order by id", Map.of()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("rowCount").asInt()).isEqualTo(3);
        assertThat(data.path("truncated").asBoolean()).isFalse();
        assertThat(data.path("elapsedMs").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(data.path("columns")).hasSize(4);
        assertThat(data.path("columns").get(0).path("name").asText()).isEqualTo("ID");
        assertThat(data.path("columns").get(0).path("dataType").asText()).isEqualTo("number");
        assertThat(data.path("columns").get(1).path("dataType").asText()).isEqualTo("string");
        assertThat(data.path("columns").get(3).path("dataType").asText()).isEqualTo("date");

        JsonNode firstRow = data.path("rows").get(0);
        assertThat(firstRow.path("ID").asLong()).isEqualTo(1);
        assertThat(firstRow.path("NAME").asText()).isEqualTo("张三");
        assertThat(firstRow.path("CREATED_AT").asText()).isEqualTo("2026-01-01");
    }

    @Test
    @DisplayName("即时预览按 :name 绑定字符串参数")
    void previewTemporary_bindsStringParameter() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/datasets/preview")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(previewRequest(
                                "select id, name from t_user where name = :name order by id",
                                Map.of("name", "李四")))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("rowCount").asInt()).isEqualTo(1);
        assertThat(data.path("rows").get(0).path("NAME").asText()).isEqualTo("李四");
    }

    @Test
    @DisplayName("结果超过 200 行时截断并标记 truncated")
    void previewTemporary_truncatesAt200() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/datasets/preview")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(previewRequest(
                                "select X as n from SYSTEM_RANGE(1, 250)", Map.of()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("rowCount").asInt()).isEqualTo(200);
        assertThat(data.path("truncated").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("SQL 执行失败返回 400 与统一错误前缀")
    void previewTemporary_badSql_returns400() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/datasets/preview")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(previewRequest(
                                "select * from not_exists_table", Map.of()))))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertThat(json(result).path("code").asInt()).isEqualTo(400);
        assertThat(json(result).path("message").asText()).startsWith("数据集执行失败：");
    }

    @Test
    @DisplayName("已保存数据集按默认参数预览，可被传入参数覆盖")
    void previewDataset_usesDefaultAndOverride() throws Exception {
        long datasetId = createDataset("预览数据集-" + suffix(),
                "select id, name from t_user where id >= :minId order by id",
                List.of(param("minId", "NUMBER", "2", true)));

        MvcResult defaultResult = mockMvc.perform(post("/api/datasets/" + datasetId + "/preview")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode defaultData = json(defaultResult).path("data");
        assertThat(defaultData.path("rowCount").asInt()).isEqualTo(2);
        assertThat(defaultData.path("rows").get(0).path("ID").asLong()).isEqualTo(2);

        MvcResult overrideResult = mockMvc.perform(post("/api/datasets/" + datasetId + "/preview")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("params", Map.of("minId", "3")))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode overrideData = json(overrideResult).path("data");
        assertThat(overrideData.path("rowCount").asInt()).isEqualTo(1);
        assertThat(overrideData.path("rows").get(0).path("ID").asLong()).isEqualTo(3);
    }

    @Test
    @DisplayName("必填参数缺失返回 400")
    void previewDataset_missingRequiredParam_returns400() throws Exception {
        long datasetId = createDataset("必填参数数据集-" + suffix(),
                "select id from t_user where id >= :minId order by id",
                List.of(param("minId", "NUMBER", null, true)));

        MvcResult result = mockMvc.perform(post("/api/datasets/" + datasetId + "/preview")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"params\":{}}"))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(result).path("message").asText()).contains("缺少必填参数：minId");
    }

    @Test
    @DisplayName("NUMBER 参数值非法返回 400")
    void previewDataset_invalidNumber_returns400() throws Exception {
        long datasetId = createDataset("数字参数数据集-" + suffix(),
                "select id from t_user where id >= :minId order by id",
                List.of(param("minId", "NUMBER", null, true)));

        MvcResult result = mockMvc.perform(post("/api/datasets/" + datasetId + "/preview")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("params", Map.of("minId", "abc")))))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(result).path("message").asText()).contains("参数 minId 的值不是合法数字");
    }

    @Test
    @DisplayName("DATE 参数按 yyyy-MM-dd 绑定")
    void previewDataset_bindsDateParameter() throws Exception {
        long datasetId = createDataset("日期参数数据集-" + suffix(),
                "select id from t_user where created_at >= :start order by id",
                List.of(param("start", "DATE", "2026-01-02", true)));

        MvcResult result = mockMvc.perform(post("/api/datasets/" + datasetId + "/preview")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = json(result).path("data");
        assertThat(data.path("rowCount").asInt()).isEqualTo(2);
        assertThat(data.path("rows").get(0).path("ID").asLong()).isEqualTo(2);
    }

    @Test
    @DisplayName("viewer 预览已保存数据集 403，匿名 401")
    void previewDataset_permissions() throws Exception {
        long datasetId = createDataset("权限数据集-" + suffix(),
                "select id from t_user", List.of());

        mockMvc.perform(post("/api/datasets/" + datasetId + "/preview")
                        .header("Authorization", bearer(viewerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/datasets/" + datasetId + "/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- helpers

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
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

    private Map<String, Object> previewRequest(String sqlText, Map<String, String> params) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("datasourceId", datasourceId);
        body.put("sqlText", sqlText);
        body.put("params", params);
        return body;
    }

    private Map<String, Object> param(String paramName, String paramType, String defaultValue, boolean required) {
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("paramName", paramName);
        param.put("paramLabel", paramName);
        param.put("paramType", paramType);
        param.put("defaultValue", defaultValue);
        param.put("required", required);
        param.put("sortNo", 1);
        return param;
    }

    private long createH2Datasource() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "预览数据源-" + suffix());
        body.put("type", "H2");
        body.put("databaseName", databaseName);
        body.put("username", "sa");
        body.put("password", "");
        MvcResult result = mockMvc.perform(post("/api/datasources")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }

    private long createDataset(String name, String sqlText, List<Map<String, Object>> params)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("datasourceId", datasourceId);
        body.put("sqlText", sqlText);
        body.put("description", "预览测试");
        body.put("status", 1);
        body.put("fields", List.of());
        body.put("params", params);
        MvcResult result = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }
}
