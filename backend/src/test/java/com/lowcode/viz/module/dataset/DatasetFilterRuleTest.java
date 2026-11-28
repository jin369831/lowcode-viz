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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 数据集数据过滤：预览应用规则、500 行内过滤后截断 200、过滤规则校验接口。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DatasetFilterRuleTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    private long datasourceId;

    private String databaseName;

    private long datasetId;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin");
        databaseName = "ds_filter_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        datasourceId = createH2Datasource(databaseName);
        initAmountTable(databaseName);

        String sql = "select NAME, AMOUNT from t_amount order by AMOUNT desc";
        datasetId = createDataset("金额数据集-" + suffix(), sql, List.of(rule("金额大于100", "AMOUNT > 100")));
    }

    @Test
    @DisplayName("即时预览应用过滤规则，返回过滤前/后行数")
    void temporaryPreviewAppliesRules() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("datasourceId", datasourceId);
        body.put("sqlText", "select NAME, AMOUNT from t_amount order by AMOUNT desc");
        body.put("params", Map.of());
        body.put("filterRules", List.of(rule("金额大于100", "AMOUNT > 100")));

        JsonNode data = preview("/api/datasets/preview", body);

        assertThat(data.path("totalRows").asInt()).isEqualTo(3);
        assertThat(data.path("returnedRows").asInt()).isEqualTo(2);
        assertThat(data.path("rowCount").asInt()).isEqualTo(2);
        assertThat(data.path("truncated").asBoolean()).isFalse();
        assertThat(data.path("rows").get(0).path("AMOUNT").decimalValue()).isEqualByComparingTo("150");
        assertThat(data.path("rows").get(1).path("AMOUNT").decimalValue()).isEqualByComparingTo("120");
    }

    @Test
    @DisplayName("已保存数据集按持久化的过滤规则预览")
    void savedDatasetPreviewUsesPersistedRules() throws Exception {
        MvcResult detail = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .get("/api/datasets/{id}", datasetId)
                                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode rules = json(detail).path("data").path("filterRules");
        assertThat(rules).hasSize(1);
        assertThat(rules.get(0).path("expression").asText()).isEqualTo("AMOUNT > 100");
        assertThat(rules.get(0).path("enabled").asBoolean()).isTrue();

        JsonNode data = preview("/api/datasets/" + datasetId + "/preview", Map.of("params", Map.of()));
        assertThat(data.path("totalRows").asInt()).isEqualTo(3);
        assertThat(data.path("returnedRows").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("已保存数据集预览可传入规则覆盖（保存前试过滤）")
    void savedDatasetPreviewAcceptsOverrideRules() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("params", Map.of());
        body.put("filterRules", List.of(rule("金额大于140", "AMOUNT > 140")));

        JsonNode data = preview("/api/datasets/" + datasetId + "/preview", body);

        assertThat(data.path("totalRows").asInt()).isEqualTo(3);
        assertThat(data.path("returnedRows").asInt()).isEqualTo(1);
        assertThat(data.path("rows").get(0).path("AMOUNT").decimalValue()).isEqualByComparingTo("150");
    }

    @Test
    @DisplayName("过滤后超过 200 行时截断并标记 truncated")
    void previewTruncatesAfterFiltering() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("datasourceId", datasourceId);
        body.put("sqlText", "select X as N from SYSTEM_RANGE(1, 250)");
        body.put("params", Map.of());
        body.put("filterRules", List.of(rule("大于0", "N > 0")));

        JsonNode data = preview("/api/datasets/preview", body);

        assertThat(data.path("totalRows").asInt()).isEqualTo(250);
        assertThat(data.path("returnedRows").asInt()).isEqualTo(200);
        assertThat(data.path("truncated").asBoolean()).isTrue();
        assertThat(data.path("rows")).hasSize(200);
    }

    @Test
    @DisplayName("规则校验接口：合法规则返回 valid=true")
    void validateFiltersAcceptsValidRules() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/datasets/validate-filters")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "filterRules", List.of(rule("金额大于100", "AMOUNT > 100"))))))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(json(result).path("data").path("valid").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("规则校验接口：语法错误返回 400 且提示规则名与字符位置")
    void validateFiltersRejectsInvalidExpression() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/datasets/validate-filters")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "filterRules", List.of(rule("金额大于100", "contains(NAME, 'x'"))))))
                .andExpect(status().isBadRequest())
                .andReturn();

        String message = json(result).path("message").asText();
        assertThat(message).contains("过滤规则「金额大于100」").contains("表达式错误").contains("缺少右括号");
    }

    @Test
    @DisplayName("保存数据集时非法过滤规则被拒绝")
    void createDatasetRejectsInvalidRules() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "非法规则数据集-" + suffix());
        body.put("datasourceId", datasourceId);
        body.put("sqlText", "select 1 as a");
        body.put("filterRules", List.of(rule("坏规则", "AMOUNT >")));

        MvcResult result = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertThat(json(result).path("message").asText())
                .contains("过滤规则「坏规则」").contains("表达式错误");
    }

    // ------------------------------------------------------------------

    private Map<String, Object> rule(String name, String expression) {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("name", name);
        rule.put("expression", expression);
        rule.put("enabled", true);
        return rule;
    }

    private JsonNode preview(String uri, Map<String, Object> body) throws Exception {
        MvcResult result = mockMvc.perform(post(uri)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data");
    }

    private void initAmountTable(String databaseName) throws Exception {
        String url = "jdbc:h2:mem:" + databaseName + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("create table t_amount (id bigint primary key, name varchar(64), amount decimal(10,2))");
            statement.execute("insert into t_amount values (1, '华东', 120), (2, '华南', 90), (3, '华北', 150)");
        }
    }

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("token").asText();
    }

    private long createH2Datasource(String dbName) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "过滤数据源-" + suffix());
        body.put("type", "H2");
        body.put("databaseName", dbName);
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

    private long createDataset(String name, String sqlText, List<Map<String, Object>> filterRules) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("datasourceId", datasourceId);
        body.put("sqlText", sqlText);
        body.put("status", 1);
        body.put("filterRules", filterRules);
        MvcResult result = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
