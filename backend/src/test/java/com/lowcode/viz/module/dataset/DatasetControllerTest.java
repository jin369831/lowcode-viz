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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 数据集管理接口测试：CRUD、字段/参数重建、筛选、权限与 SQL 安全拦截。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DatasetControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    private String designerToken;

    private String viewerToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin");
        designerToken = login("designer");
        viewerToken = login("viewer");
    }

    @Test
    @DisplayName("分页列表返回统一结构并附带数据源名称与字段")
    void list_returnsPagedStructure() throws Exception {
        long datasourceId = createH2Datasource("报表库-" + suffix());
        long datasetId = createDataset(adminToken, "用户数据集-" + suffix(), datasourceId,
                "select id, username, nickname from sys_user",
                List.of(field("id", "编号", "number", "MEASURE", "number"),
                        field("username", "账号", "string", "DIMENSION", null)),
                List.of());

        MvcResult result = mockMvc.perform(get("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .param("pageNum", "1").param("pageSize", "5"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = json(result).path("data");
        assertThat(data.path("total").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(data.path("pageNum").asInt()).isEqualTo(1);
        assertThat(data.path("pageSize").asInt()).isEqualTo(5);

        JsonNode record = findById(data.path("records"), datasetId);
        assertThat(record).isNotNull();
        assertThat(record.path("datasourceName").asText()).startsWith("报表库-");
        assertThat(record.path("fields")).hasSize(2);
        assertThat(record.path("params").isArray()).isTrue();
    }

    @Test
    @DisplayName("列表支持 keyword / datasourceId / status 筛选")
    void list_supportsFilters() throws Exception {
        long datasource1 = createH2Datasource("库一-" + suffix());
        long datasource2 = createH2Datasource("库二-" + suffix());
        String nameA = "订单数据集-" + suffix();
        String nameB = "报表数据集-" + suffix();
        long idA = createDataset(adminToken, nameA, datasource1, "select 1 as a", List.of(), List.of());
        long idB = createDataset(adminToken, nameB, datasource2, "select 2 as b", List.of(), List.of(), 0);

        MvcResult byKeyword = mockMvc.perform(get("/api/datasets")
                        .header("Authorization", bearer(adminToken)).param("keyword", nameA))
                .andExpect(status().isOk()).andReturn();
        JsonNode records = json(byKeyword).path("data").path("records");
        assertThat(json(byKeyword).path("data").path("total").asLong()).isEqualTo(1);
        assertThat(records.get(0).path("id").asLong()).isEqualTo(idA);

        MvcResult byDatasource = mockMvc.perform(get("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .param("datasourceId", String.valueOf(datasource2)))
                .andExpect(status().isOk()).andReturn();
        JsonNode datasourceRecords = json(byDatasource).path("data").path("records");
        List<Long> ids = new ArrayList<>();
        datasourceRecords.forEach(node -> ids.add(node.path("id").asLong()));
        assertThat(ids).contains(idB).doesNotContain(idA);

        MvcResult byStatus = mockMvc.perform(get("/api/datasets")
                        .header("Authorization", bearer(adminToken)).param("status", "0"))
                .andExpect(status().isOk()).andReturn();
        assertThat(idsOf(json(byStatus).path("data").path("records"))).contains(idB);
    }

    @Test
    @DisplayName("新建数据集保存字段与参数，详情可回读")
    void create_persistsFieldsAndParams() throws Exception {
        long datasourceId = createH2Datasource("库-" + suffix());
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("paramName", "minId");
        param.put("paramLabel", "最小 ID");
        param.put("paramType", "NUMBER");
        param.put("defaultValue", "1");
        param.put("required", true);
        param.put("sortNo", 1);

        long datasetId = createDataset(adminToken, "参数数据集-" + suffix(), datasourceId,
                "select id from sys_user where id >= :minId",
                List.of(field("id", "编号", "number", "MEASURE", "number")),
                List.of(param));

        MvcResult result = mockMvc.perform(get("/api/datasets/" + datasetId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = json(result).path("data");
        assertThat(data.path("sqlText").asText()).contains(":minId");
        assertThat(data.path("status").asInt()).isEqualTo(1);
        assertThat(data.path("fields")).hasSize(1);
        assertThat(data.path("fields").get(0).path("columnLabel").asText()).isEqualTo("编号");
        assertThat(data.path("params")).hasSize(1);
        assertThat(data.path("params").get(0).path("paramName").asText()).isEqualTo("minId");
        assertThat(data.path("params").get(0).path("required").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("修改数据集整体覆盖字段与参数")
    void update_replacesChildren() throws Exception {
        long datasourceId = createH2Datasource("库-" + suffix());
        long datasetId = createDataset(adminToken, "待改数据集-" + suffix(), datasourceId,
                "select id, username from sys_user",
                List.of(field("id", "编号", "number", "MEASURE", "number"),
                        field("username", "账号", "string", "DIMENSION", null)),
                List.of());

        Map<String, Object> body = datasetBody("已改数据集-" + suffix(), datasourceId,
                "select id from sys_user",
                List.of(field("id", "编号2", "number", "MEASURE", "number")), List.of());
        mockMvc.perform(put("/api/datasets/" + datasetId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());

        JsonNode data = json(mockMvc.perform(get("/api/datasets/" + datasetId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andReturn()).path("data");
        assertThat(data.path("name").asText()).startsWith("已改数据集-");
        assertThat(data.path("fields")).hasSize(1);
        assertThat(data.path("fields").get(0).path("columnLabel").asText()).isEqualTo("编号2");
        assertThat(data.path("params")).isEmpty();
    }

    @Test
    @DisplayName("删除后详情返回 400，字段参数随之逻辑删除")
    void delete_removesDataset() throws Exception {
        long datasourceId = createH2Datasource("库-" + suffix());
        long datasetId = createDataset(adminToken, "待删数据集-" + suffix(), datasourceId,
                "select id from sys_user", List.of(), List.of());

        mockMvc.perform(delete("/api/datasets/" + datasetId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(get("/api/datasets/" + datasetId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest()).andReturn();
        assertThat(json(result).path("code").asInt()).isEqualTo(400);
        assertThat(json(result).path("message").asText()).contains("数据集不存在");
    }

    @Test
    @DisplayName("designer 可新建/修改/删除；viewer 无权限；匿名 401")
    void permissions_areEnforced() throws Exception {
        long datasourceId = createH2Datasource("库-" + suffix());
        long datasetId = createDataset(designerToken, "设计器数据集-" + suffix(), datasourceId,
                "select id from sys_user", List.of(), List.of());

        Map<String, Object> body = datasetBody("设计器数据集2-" + suffix(), datasourceId,
                "select username from sys_user", List.of(), List.of());
        mockMvc.perform(put("/api/datasets/" + datasetId)
                        .header("Authorization", bearer(designerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/datasets/" + datasetId)
                        .header("Authorization", bearer(designerToken)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/datasets").header("Authorization", bearer(viewerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/datasets"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("数据集下拉选项登录即可访问")
    void options_accessibleForAnyLoginUser() throws Exception {
        long datasourceId = createH2Datasource("库-" + suffix());
        String name = "选项数据集-" + suffix();
        long datasetId = createDataset(adminToken, name, datasourceId,
                "select id from sys_user", List.of(), List.of());

        MvcResult result = mockMvc.perform(get("/api/datasets/options")
                        .header("Authorization", bearer(viewerToken)))
                .andExpect(status().isOk()).andReturn();
        JsonNode data = json(result).path("data");
        assertThat(idsOf(data)).contains(datasetId);
    }

    @Test
    @DisplayName("非法 SQL（多语句 / DML）被拒绝")
    void invalidSql_rejected() throws Exception {
        long datasourceId = createH2Datasource("库-" + suffix());
        Map<String, Object> multi = datasetBody("多语句数据集-" + suffix(), datasourceId,
                "select 1; drop table sys_user", List.of(), List.of());
        MvcResult result = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(multi)))
                .andExpect(status().isBadRequest()).andReturn();
        assertThat(json(result).path("message").asText()).contains("仅允许单条 SQL 语句");

        Map<String, Object> dml = datasetBody("DML数据集-" + suffix(), datasourceId,
                "delete from sys_user", List.of(), List.of());
        MvcResult dmlResult = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dml)))
                .andExpect(status().isBadRequest()).andReturn();
        assertThat(json(dmlResult).path("message").asText()).contains("仅允许单条 SELECT 或 WITH");
    }

    @Test
    @DisplayName("数据集重名、字段重名、数据源不存在均返回 400")
    void duplicateAndReferenceValidation() throws Exception {
        long datasourceId = createH2Datasource("库-" + suffix());
        String name = "唯一名-" + suffix();
        createDataset(adminToken, name, datasourceId, "select id from sys_user", List.of(), List.of());

        MvcResult duplicateName = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                datasetBody(name, datasourceId, "select id from sys_user",
                                        List.of(), List.of()))))
                .andExpect(status().isBadRequest()).andReturn();
        assertThat(json(duplicateName).path("message").asText()).contains("数据集名称已存在");

        Map<String, Object> duplicateFieldBody = datasetBody("字段重名-" + suffix(), datasourceId,
                "select id from sys_user",
                List.of(field("id", "编号", "number", "MEASURE", null),
                        field("id", "编号2", "number", "MEASURE", null)), List.of());
        MvcResult duplicateField = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateFieldBody)))
                .andExpect(status().isBadRequest()).andReturn();
        assertThat(json(duplicateField).path("message").asText()).contains("字段名重复");

        Map<String, Object> missingDatasource = datasetBody("无数据源-" + suffix(), 999999L,
                "select 1 as a", List.of(), List.of());
        MvcResult missing = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingDatasource)))
                .andExpect(status().isBadRequest()).andReturn();
        assertThat(json(missing).path("message").asText()).contains("数据源不存在");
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

    private List<Long> idsOf(JsonNode nodes) {
        List<Long> ids = new ArrayList<>();
        nodes.forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }

    private JsonNode findById(JsonNode nodes, long id) {
        for (JsonNode node : nodes) {
            if (node.path("id").asLong() == id) {
                return node;
            }
        }
        return null;
    }

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("token").asText();
    }

    private long createH2Datasource(String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("type", "H2");
        body.put("databaseName", "ds_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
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

    private Map<String, Object> field(String columnName, String label, String dataType,
                                      String fieldRole, String format) {
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("columnName", columnName);
        field.put("columnLabel", label);
        field.put("dataType", dataType);
        field.put("fieldRole", fieldRole);
        field.put("format", format);
        field.put("sortNo", 1);
        return field;
    }

    private Map<String, Object> datasetBody(String name, long datasourceId, String sqlText,
                                            List<Map<String, Object>> fields,
                                            List<Map<String, Object>> params) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("datasourceId", datasourceId);
        body.put("sqlText", sqlText);
        body.put("description", "测试数据集");
        body.put("status", 1);
        body.put("fields", fields);
        body.put("params", params);
        return body;
    }

    private long createDataset(String token, String name, long datasourceId, String sqlText,
                               List<Map<String, Object>> fields, List<Map<String, Object>> params)
            throws Exception {
        return createDataset(token, name, datasourceId, sqlText, fields, params, 1);
    }

    private long createDataset(String token, String name, long datasourceId, String sqlText,
                               List<Map<String, Object>> fields, List<Map<String, Object>> params,
                               int status) throws Exception {
        Map<String, Object> body = datasetBody(name, datasourceId, sqlText, fields, params);
        body.put("status", status);
        MvcResult result = mockMvc.perform(post("/api/datasets")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }
}
