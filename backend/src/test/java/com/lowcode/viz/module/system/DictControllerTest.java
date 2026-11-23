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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 系统字典接口测试：类型与数据 CRUD、去重校验、级联删除、下拉选项、权限。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DictControllerTest {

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
    @DisplayName("字典类型与数据完整 CRUD，删除类型级联删除数据")
    void crudAndCascadeDelete() throws Exception {
        String dictType = "order_status_" + suffix();
        long typeId = createType(dictType, "订单状态");
        long enabledId = createData(dictType, "已支付", "PAID", 1, 1, "success");
        createData(dictType, "已取消", "CANCELED", 2, 0, "danger");

        // 数据列表（含停用）
        MvcResult list = mockMvc.perform(get("/api/system/dicts/" + dictType + "/data")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(list).path("data")).hasSize(2);

        // 下拉选项只返回启用数据
        MvcResult options = mockMvc.perform(get("/api/system/dicts/options/" + dictType)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode optionData = json(options).path("data");
        assertThat(optionData).hasSize(1);
        assertThat(optionData.get(0).path("label").asText()).isEqualTo("已支付");
        assertThat(optionData.get(0).path("value").asText()).isEqualTo("PAID");
        assertThat(optionData.get(0).path("tagType").asText()).isEqualTo("success");

        // 编辑类型与数据
        mockMvc.perform(put("/api/system/dicts/" + typeId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(typeBody(dictType, "订单状态-改", 1))))
                .andExpect(status().isOk());
        Map<String, Object> dataBody = dataBody(dictType, "已支付", "PAID", 1, 1, "info");
        mockMvc.perform(put("/api/system/dicts/data/" + enabledId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dataBody)))
                .andExpect(status().isOk());

        // 删除类型：级联逻辑删除数据
        mockMvc.perform(delete("/api/system/dicts/" + typeId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        MvcResult afterDelete = mockMvc.perform(get("/api/system/dicts/" + dictType + "/data")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json(afterDelete).path("data")).isEmpty();
    }

    @Test
    @DisplayName("重复字典类型返回 400")
    void duplicateDictType_rejected() throws Exception {
        String dictType = "dup_type_" + suffix();
        createType(dictType, "重复类型");
        mockMvc.perform(post("/api/system/dicts")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(typeBody(dictType, "重复类型2", 1))))
                .andExpect(status().isBadRequest())
                .andExpect(result -> assertThat(message(result)).isEqualTo("字典类型已存在"));
    }

    @Test
    @DisplayName("字典类型编码非法返回 400")
    void invalidDictType_rejected() throws Exception {
        mockMvc.perform(post("/api/system/dicts")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(typeBody("bad-type", "非法类型", 1))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("字典数据所属类型不存在返回 400")
    void createData_withUnknownType_rejected() throws Exception {
        mockMvc.perform(post("/api/system/dicts/data")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                dataBody("no_such_type_" + suffix(), "标签", "V", 1, 1, null))))
                .andExpect(status().isBadRequest())
                .andExpect(result -> assertThat(message(result)).isEqualTo("字典类型不存在"));
    }

    @Test
    @DisplayName("viewer 无字典管理权限，匿名访问返回 401")
    void permissions_areEnforced() throws Exception {
        mockMvc.perform(get("/api/system/dicts")
                        .header("Authorization", bearer(viewerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/system/dicts"))
                .andExpect(status().isUnauthorized());
    }

    private long createType(String dictType, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/system/dicts")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(typeBody(dictType, name, 1))))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }

    private long createData(String dictType, String label, String value, int sort, int status, String tagType)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/system/dicts/data")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                dataBody(dictType, label, value, sort, status, tagType))))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("data").path("id").asLong();
    }

    private Map<String, Object> typeBody(String dictType, String name, Integer status) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("dictName", name);
        body.put("dictType", dictType);
        body.put("status", status);
        body.put("remark", "测试字典");
        return body;
    }

    private Map<String, Object> dataBody(String dictType, String label, String value,
                                         Integer sort, Integer status, String tagType) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("dictType", dictType);
        body.put("dictLabel", label);
        body.put("dictValue", value);
        body.put("dictSort", sort);
        body.put("status", status);
        body.put("tagType", tagType);
        body.put("remark", "测试数据");
        return body;
    }

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String message(MvcResult result) throws Exception {
        return json(result).path("message").asText();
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
