package com.lowcode.viz.module.dataset;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.dataset.dto.ComponentFilterRequest;
import com.lowcode.viz.module.dataset.filter.ComponentFilterEvaluator;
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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 组件级过滤（P1 组件过滤）：
 * 操作符语义、字段不存在的 400、与数据集规则的叠加（3→2→1），
 * 以及查看端按 componentUid 从快照强制应用、忽略客户端 componentFilters。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ComponentFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ComponentFilterEvaluator evaluator;

    private String adminToken;

    private long datasourceId;

    private String databaseName;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login();
        databaseName = "ds_comp_" + suffix();
        datasourceId = createDatasource();
        initTable();
    }

    // ------------------------------------------------------------ 操作符语义

    @Test
    @DisplayName("EQ：数字按数值比较（120 与 120.0 相等）")
    void eq_numericComparison() {
        List<Map<String, Object>> rows = rows(row("AMOUNT", new BigDecimal("120")),
                row("AMOUNT", new BigDecimal("90")));
        List<Map<String, Object>> result = evaluator.filter(
                List.of(filter("AMOUNT", "EQ", "120.0")), rows, List.of("AMOUNT"));
        assertThat(result).hasSize(1);
        assertThat(result.get(0).get("AMOUNT")).isEqualTo(new BigDecimal("120"));
    }

    @Test
    @DisplayName("EQ/NE：字符串忽略大小写")
    void eqNe_stringIgnoreCase() {
        List<Map<String, Object>> rows = rows(row("REGION", "Android"), row("REGION", "iOS"));
        assertThat(evaluator.filter(List.of(filter("REGION", "EQ", "android")), rows, List.of("REGION")))
                .hasSize(1);
        assertThat(evaluator.filter(List.of(filter("REGION", "NE", "ANDROID")), rows, List.of("REGION")))
                .hasSize(1)
                .extracting(r -> r.get("REGION")).containsExactly("iOS");
    }

    @Test
    @DisplayName("GT/GE/LT/LE：数字比较")
    void comparison_numeric() {
        List<Map<String, Object>> rows = rows(
                row("AMOUNT", 90), row("AMOUNT", 120), row("AMOUNT", 150));
        assertThat(evaluator.filter(List.of(filter("AMOUNT", "GT", "100")), rows, List.of("AMOUNT")))
                .hasSize(2);
        assertThat(evaluator.filter(List.of(filter("AMOUNT", "GE", "120")), rows, List.of("AMOUNT")))
                .hasSize(2);
        assertThat(evaluator.filter(List.of(filter("AMOUNT", "LT", "120")), rows, List.of("AMOUNT")))
                .hasSize(1);
        assertThat(evaluator.filter(List.of(filter("AMOUNT", "LE", "90")), rows, List.of("AMOUNT")))
                .hasSize(1);
    }

    @Test
    @DisplayName("GT：两侧都不是数字时按字符串字典序")
    void comparison_stringLexical() {
        List<Map<String, Object>> rows = rows(row("NAME", "banana"), row("NAME", "apple"));
        assertThat(evaluator.filter(List.of(filter("NAME", "GT", "apple")), rows, List.of("NAME")))
                .hasSize(1)
                .extracting(r -> r.get("NAME")).containsExactly("banana");
    }

    @Test
    @DisplayName("比较值非法（数字列传非数字）视为不匹配且不报错")
    void invalidNumberValue_notMatched() {
        List<Map<String, Object>> rows = rows(row("AMOUNT", 120), row("AMOUNT", 90));
        assertThat(evaluator.filter(List.of(filter("AMOUNT", "GT", "abc")), rows, List.of("AMOUNT")))
                .isEmpty();
        assertThat(evaluator.filter(List.of(filter("AMOUNT", "EQ", "abc")), rows, List.of("AMOUNT")))
                .isEmpty();
    }

    @Test
    @DisplayName("CONTAINS/STARTS_WITH/ENDS_WITH：字符串忽略大小写")
    void stringFunctions_ignoreCase() {
        List<Map<String, Object>> rows = rows(
                row("REGION", "华东"), row("REGION", "华南"), row("REGION", "华北"));
        assertThat(evaluator.filter(List.of(filter("REGION", "CONTAINS", "华")), rows, List.of("REGION")))
                .hasSize(3);
        assertThat(evaluator.filter(List.of(filter("REGION", "STARTS_WITH", "华")), rows, List.of("REGION")))
                .hasSize(3);
        assertThat(evaluator.filter(List.of(filter("REGION", "ENDS_WITH", "南")), rows, List.of("REGION")))
                .hasSize(1);
    }

    @Test
    @DisplayName("IN：英文逗号分隔、去空白、忽略大小写")
    void in_commaSeparated_ignoreCase() {
        List<Map<String, Object>> rows = rows(
                row("REGION", "华东"), row("REGION", "华南"), row("REGION", "华北"));
        assertThat(evaluator.filter(List.of(filter("REGION", "IN", " 华南 , 华东 ")), rows, List.of("REGION")))
                .hasSize(2);

        List<Map<String, Object>> platforms = rows(row("OS", "Android"), row("OS", "iOS"));
        assertThat(evaluator.filter(List.of(filter("OS", "IN", "android,ios")), platforms, List.of("OS")))
                .hasSize(2);
    }

    @Test
    @DisplayName("IS_NULL / NOT_NULL")
    void isNull_notNull() {
        List<Map<String, Object>> rows = rows(row("V", null), row("V", 1));
        assertThat(evaluator.filter(List.of(filter("V", "IS_NULL", null)), rows, List.of("V")))
                .hasSize(1);
        assertThat(evaluator.filter(List.of(filter("V", "NOT_NULL", null)), rows, List.of("V")))
                .hasSize(1);
    }

    @Test
    @DisplayName("字段不存在返回 400，消息包含字段名")
    void unknownField_returns400() {
        List<Map<String, Object>> rows = rows(row("AMOUNT", 120));
        assertThatThrownBy(() -> evaluator.filter(
                List.of(filter("NOPE", "EQ", "1")), rows, List.of("AMOUNT")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("组件过滤条件错误：字段「NOPE」不存在");
    }

    @Test
    @DisplayName("字段名不区分大小写")
    void fieldCaseInsensitive() {
        List<Map<String, Object>> rows = rows(row("AMOUNT", 120), row("AMOUNT", 90));
        assertThat(evaluator.filter(List.of(filter("amount", "GT", "100")), rows, List.of("AMOUNT")))
                .hasSize(1);
    }

    @Test
    @DisplayName("超过 10 条条件返回 400")
    void tooManyFilters_returns400() {
        List<ComponentFilterRequest> filters = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            filters.add(filter("AMOUNT", "GT", "1"));
        }
        assertThatThrownBy(() -> evaluator.validate(filters))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("最多 10 条");
    }

    @Test
    @DisplayName("IN 超过 20 个值返回 400")
    void inTooManyValues_returns400() {
        StringBuilder value = new StringBuilder();
        for (int i = 0; i < 21; i++) {
            value.append(i == 0 ? "" : ",").append(i);
        }
        assertThatThrownBy(() -> evaluator.validate(List.of(filter("AMOUNT", "IN", value.toString()))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("IN 最多支持 20 个值");
    }

    // ------------------------------------------------------------ 与数据集规则叠加

    @Test
    @DisplayName("即时预览：数据集规则 3→2，再叠加组件条件 2→1")
    void temporaryPreview_stacksRulesAndComponentFilters() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("datasourceId", datasourceId);
        body.put("sqlText", "select ID, REGION, AMOUNT from t_amount order by AMOUNT desc");
        body.put("filterRules", List.of(rule("金额大于100", "AMOUNT > 100")));
        body.put("componentFilters", List.of(filter("REGION", "EQ", "华东")));

        JsonNode data = json(postJson("/api/datasets/preview", adminToken, body)).path("data");
        assertThat(data.path("totalRows").asInt()).isEqualTo(3);
        assertThat(data.path("returnedRows").asInt()).isEqualTo(1);
        assertThat(data.path("rows")).hasSize(1);
        assertThat(data.path("rows").get(0).path("AMOUNT").decimalValue())
                .isEqualByComparingTo(new BigDecimal("120"));
    }

    @Test
    @DisplayName("已保存数据集预览：先应用保存的规则，再应用组件条件")
    void savedDatasetPreview_appliesSavedRulesThenFilters() throws Exception {
        long datasetId = createDataset("select ID, REGION, AMOUNT from t_amount order by AMOUNT desc",
                List.of(rule("金额大于100", "AMOUNT > 100")));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("params", Map.of());
        body.put("componentFilters", List.of(filter("REGION", "EQ", "华东")));

        JsonNode data = json(postJson("/api/datasets/" + datasetId + "/preview", adminToken, body))
                .path("data");
        assertThat(data.path("totalRows").asInt()).isEqualTo(3);
        assertThat(data.path("returnedRows").asInt()).isEqualTo(1);
        assertThat(data.path("rows").get(0).path("REGION").asText()).isEqualTo("华东");
    }

    @Test
    @DisplayName("已保存数据集预览：组件字段不存在返回 400")
    void savedDatasetPreview_unknownField_returns400() throws Exception {
        long datasetId = createDataset("select ID, REGION, AMOUNT from t_amount order by AMOUNT desc",
                List.of());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("componentFilters", List.of(filter("NOPE", "EQ", "1")));

        MvcResult result = mockMvc.perform(post("/api/datasets/" + datasetId + "/preview")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(result).path("message").asText())
                .isEqualTo("组件过滤条件错误：字段「NOPE」不存在");
    }

    // ------------------------------------------------------------ 查看端按 componentUid

    @Test
    @DisplayName("查看端按快照组件条件过滤，客户端伪造 componentFilters 无效")
    void view_appliesSnapshotFiltersAndIgnoresClient() throws Exception {
        long datasetId = createDataset("select ID, REGION, AMOUNT from t_amount order by AMOUNT desc",
                List.of());
        long pageId = createPublishedPage(datasetId, List.of(filter("AMOUNT", "GT", "100")));
        String token = createShare(pageId, "PUBLIC", null);

        // 客户端试图追加「REGION EQ 华南」（90），若被采纳会得到 0 行；快照条件是 AMOUNT > 100 → 2 行
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("params", Map.of());
        body.put("componentUid", "c-bar");
        body.put("componentFilters", List.of(filter("REGION", "EQ", "华南")));

        JsonNode data = json(postJson("/api/view/" + token + "/datasets/" + datasetId + "/preview", null, body))
                .path("data");
        assertThat(data.path("totalRows").asInt()).isEqualTo(3);
        assertThat(data.path("returnedRows").asInt()).isEqualTo(2);
        assertThat(data.path("rows")).hasSize(2);
        assertThat(data.path("rows").get(0).path("AMOUNT").decimalValue())
                .isEqualByComparingTo(new BigDecimal("150"));
        assertThat(data.path("rows").get(1).path("AMOUNT").decimalValue())
                .isEqualByComparingTo(new BigDecimal("120"));
    }

    @Test
    @DisplayName("查看端缺 componentUid 返回 400")
    void view_missingComponentUid_returns400() throws Exception {
        long datasetId = createDataset("select ID, REGION, AMOUNT from t_amount", List.of());
        long pageId = createPublishedPage(datasetId, List.of());
        String token = createShare(pageId, "PUBLIC", null);

        MvcResult result = mockMvc.perform(post("/api/view/" + token + "/datasets/" + datasetId + "/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"params\":{}}"))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(result).path("message").asText()).isEqualTo("组件不存在或不属于该分享页面");
    }

    @Test
    @DisplayName("查看端 componentUid 不存在返回 400")
    void view_unknownComponentUid_returns400() throws Exception {
        long datasetId = createDataset("select ID, REGION, AMOUNT from t_amount", List.of());
        long pageId = createPublishedPage(datasetId, List.of());
        String token = createShare(pageId, "PUBLIC", null);

        MvcResult result = mockMvc.perform(post("/api/view/" + token + "/datasets/" + datasetId + "/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"componentUid\":\"nope\"}"))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(result).path("message").asText()).isEqualTo("组件不存在或不属于该分享页面");
    }

    @Test
    @DisplayName("查看端组件未引用该数据集返回 403")
    void view_componentNotReferencingDataset_returns403() throws Exception {
        long datasetId = createDataset("select ID, REGION, AMOUNT from t_amount", List.of());
        long pageId = createPublishedPage(datasetId, List.of(filter("AMOUNT", "GT", "100")));
        String token = createShare(pageId, "PUBLIC", null);

        MvcResult result = mockMvc.perform(post("/api/view/" + token + "/datasets/999999/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"componentUid\":\"c-bar\"}"))
                .andExpect(status().isForbidden())
                .andReturn();
        assertThat(json(result).path("message").asText()).isEqualTo("该组件未引用此数据集");
    }

    // ------------------------------------------------------------ helpers

    private ComponentFilterRequest filter(String field, String op, String value) {
        ComponentFilterRequest request = new ComponentFilterRequest();
        request.setField(field);
        request.setOp(op);
        request.setValue(value);
        return request;
    }

    private Map<String, Object> rule(String name, String expression) {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("name", name);
        rule.put("expression", expression);
        rule.put("enabled", true);
        return rule;
    }

    private Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put((String) keyValues[i], keyValues[i + 1]);
        }
        return row;
    }

    @SafeVarargs
    private List<Map<String, Object>> rows(Map<String, Object>... items) {
        return new ArrayList<>(List.of(items));
    }

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private MvcResult postJson(String url, String token, Object body) throws Exception {
        var builder = post(url).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body));
        if (token != null) {
            builder.header("Authorization", bearer(token));
        }
        return mockMvc.perform(builder).andExpect(status().isOk()).andReturn();
    }

    private String login() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("token").asText();
    }

    /** 建 H2 数据源：databaseName 同时用作内存库名 */
    private long createDatasource() throws Exception {
        Map<String, Object> datasource = new LinkedHashMap<>();
        datasource.put("name", "组件过滤H2-" + suffix());
        datasource.put("type", "H2");
        datasource.put("databaseName", databaseName);
        datasource.put("username", "sa");
        datasource.put("password", "");
        JsonNode data = json(postJson("/api/datasources", adminToken, datasource)).path("data");
        return data.path("id").asLong();
    }

    /** 直接连 H2 内存库建表并插入 120 / 90 / 150 三行 */
    private void initTable() throws Exception {
        String url = "jdbc:h2:mem:" + databaseName + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("create table t_amount ("
                    + "id bigint primary key, region varchar(32), amount decimal(10,2))");
            statement.execute("insert into t_amount values "
                    + "(1, '华东', 120), (2, '华南', 90), (3, '华北', 150)");
        }
    }

    private long createDataset(String sqlText, List<Map<String, Object>> filterRules) throws Exception {
        Map<String, Object> dataset = new LinkedHashMap<>();
        dataset.put("name", "组件过滤集-" + suffix());
        dataset.put("datasourceId", datasourceId);
        dataset.put("sqlText", sqlText);
        dataset.put("status", 1);
        if (!filterRules.isEmpty()) {
            dataset.put("filterRules", filterRules);
        }
        JsonNode data = json(postJson("/api/datasets", adminToken, dataset)).path("data");
        return data.path("id").asLong();
    }

    /** 建页面（BAR 组件 data 带组件过滤条件）→ 发布 → 返回页面 id */
    private long createPublishedPage(long boundDatasetId, List<ComponentFilterRequest> filters) throws Exception {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("datasetId", boundDatasetId);
        data.put("dimensionField", "REGION");
        data.put("metrics", List.of(Map.of("field", "AMOUNT", "agg", "SUM")));
        if (!filters.isEmpty()) {
            data.put("filters", filters);
        }

        Map<String, Object> component = new LinkedHashMap<>();
        component.put("uid", "c-bar");
        component.put("compType", "BAR");
        component.put("name", "柱状图");
        component.put("x", 0);
        component.put("y", 0);
        component.put("w", 600);
        component.put("h", 400);
        component.put("props", Map.of("title", "组件过滤"));
        component.put("data", data);

        Map<String, Object> page = new LinkedHashMap<>();
        page.put("name", "组件过滤页-" + suffix());
        page.put("canvas", Map.of("width", 1920, "height", 1080));
        page.put("status", 1);
        page.put("components", List.of(component));
        long pageId = json(postJson("/api/pages", adminToken, page)).path("data").path("id").asLong();

        postJson("/api/pages/" + pageId + "/publish", adminToken, Map.of("remark", "组件过滤测试"));
        return pageId;
    }

    private String createShare(long pageId, String accessMode, String password) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pageId", pageId);
        body.put("accessMode", accessMode);
        if (password != null) {
            body.put("password", password);
        }
        return json(postJson("/api/shares", adminToken, body)).path("data").path("token").asText();
    }
}
