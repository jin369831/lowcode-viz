package com.lowcode.viz.module.workbench;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.datasource.mapper.DsDatasourceMapper;
import com.lowcode.viz.module.dataset.mapper.DsDatasetMapper;
import com.lowcode.viz.module.page.mapper.VizPageMapper;
import com.lowcode.viz.module.share.mapper.VizShareMapper;
import com.lowcode.viz.module.template.mapper.VizTemplateMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 工作台概览接口测试：counts / trend / recentPages / recentDatasets / 未登录。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class WorkbenchSummaryTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private DsDatasourceMapper datasourceMapper;

    @Autowired
    private DsDatasetMapper datasetMapper;

    @Autowired
    private VizPageMapper pageMapper;

    @Autowired
    private VizTemplateMapper templateMapper;

    @Autowired
    private VizShareMapper shareMapper;

    @Test
    void summary_returnsCountsMatchingDatabase() throws Exception {
        long datasources = datasourceMapper.selectCount(null);
        long datasets = datasetMapper.selectCount(null);
        long pages = pageMapper.selectCount(null);
        long templates = templateMapper.selectCount(null);
        long shares = shareMapper.selectCount(null);

        long datasourceId = insertDatasource("工作台数据源");
        insertDataset("工作台数据集", datasourceId);
        long pageId = insertPage("工作台页面", LocalDateTime.now(ZONE));
        insertTemplate("工作台模板");
        insertShare(pageId);

        JsonNode data = summary(login());
        JsonNode counts = data.path("counts");
        assertThat(counts.path("datasources").asLong()).isEqualTo(datasources + 1);
        assertThat(counts.path("datasets").asLong()).isEqualTo(datasets + 1);
        assertThat(counts.path("pages").asLong()).isEqualTo(pages + 1);
        assertThat(counts.path("templates").asLong()).isEqualTo(templates + 1);
        assertThat(counts.path("shares").asLong()).isEqualTo(shares + 1);
    }

    @Test
    void trend_coversSevenDaysAndEndsToday() throws Exception {
        insertPage("今日页面", LocalDateTime.now(ZONE));
        insertDataset("今日数据集", null);

        JsonNode trend = summary(login()).path("trend");
        JsonNode dates = trend.path("dates");
        JsonNode pageSeries = trend.path("pages");
        JsonNode datasetSeries = trend.path("datasets");

        LocalDate today = LocalDate.now(ZONE);
        assertThat(dates.size()).isEqualTo(7);
        assertThat(pageSeries.size()).isEqualTo(7);
        assertThat(datasetSeries.size()).isEqualTo(7);
        assertThat(dates.get(0).asText()).isEqualTo(today.minusDays(6).toString());
        assertThat(dates.get(6).asText()).isEqualTo(today.toString());
        assertThat(pageSeries.get(6).asLong()).isGreaterThanOrEqualTo(1);
        assertThat(datasetSeries.get(6).asLong()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void recentPages_orderedByUpdateTimeAndLimitedToFive() throws Exception {
        LocalDateTime base = LocalDateTime.of(2026, 11, 28, 10, 0, 0);
        long latestPageId = 0;
        for (int i = 0; i < 6; i++) {
            long id = insertPage("页面-" + i, base.plusMinutes(i));
            if (i == 5) {
                latestPageId = id;
            }
        }
        insertComponent(latestPageId, "c-1");
        insertComponent(latestPageId, "c-2");

        JsonNode recentPages = summary(login()).path("recentPages");
        assertThat(recentPages.size()).isEqualTo(5);
        assertThat(recentPages.get(0).path("name").asText()).isEqualTo("页面-5");
        assertThat(recentPages.get(1).path("name").asText()).isEqualTo("页面-4");
        assertThat(recentPages.get(0).path("id").asLong()).isEqualTo(latestPageId);
        assertThat(recentPages.get(0).path("componentCount").asLong()).isEqualTo(2);
        assertThat(recentPages.get(0).path("updateTime").asText())
                .matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
        for (int i = 1; i < recentPages.size(); i++) {
            assertThat(recentPages.get(i).path("updateTime").asText())
                    .isLessThan(recentPages.get(i - 1).path("updateTime").asText());
        }
    }

    @Test
    void recentDatasets_returnsDatasourceNameAndNullWhenDatasourceDeleted() throws Exception {
        long datasourceId = insertDatasource("待删除数据源");
        long datasetId = insertDataset("最近数据集", datasourceId);

        JsonNode recentDatasets = summary(login()).path("recentDatasets");
        JsonNode item = findById(recentDatasets, datasetId);
        assertThat(item).isNotNull();
        assertThat(item.path("datasourceName").asText()).isEqualTo("待删除数据源");

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE ds_datasource SET deleted = 1 WHERE id = ?")) {
            statement.setLong(1, datasourceId);
            statement.executeUpdate();
        }

        JsonNode afterDelete = findById(summary(login()).path("recentDatasets"), datasetId);
        assertThat(afterDelete).isNotNull();
        assertThat(afterDelete.path("datasourceName").isNull()).isTrue();
    }

    @Test
    void summary_withoutLogin_returns401() throws Exception {
        mockMvc.perform(get("/api/workbench/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    // ------------------------------------------------------------------
    // 测试数据构造（直接走 JDBC，便于精确控制 update_time）
    // ------------------------------------------------------------------

    private JsonNode summary(String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/workbench/summary")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String body = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        return objectMapper.readTree(body).path("data");
    }

    private String login() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8))
                .path("data").path("token").asText();
    }

    private JsonNode findById(JsonNode array, long id) {
        for (JsonNode node : array) {
            if (node.path("id").asLong() == id) {
                return node;
            }
        }
        return null;
    }

    private long insertDatasource(String name) throws Exception {
        String sql = "INSERT INTO ds_datasource (name, type, host, port, database_name, username, "
                + "pool_max, pool_timeout, status) VALUES (?, 'H2', 'localhost', 0, 'demo', 'sa', 10, 30, 1)";
        return insertAndReturnId(sql, name);
    }

    private long insertDataset(String name, Long datasourceId) throws Exception {
        String sql = "INSERT INTO ds_dataset (name, datasource_id, sql_text, status) VALUES (?, ?, 'select 1', 1)";
        return insertAndReturnId(sql, name, datasourceId == null ? 0L : datasourceId);
    }

    private long insertPage(String name, LocalDateTime updateTime) throws Exception {
        String sql = "INSERT INTO viz_page (name, canvas_json, status, version, create_time, update_time) "
                + "VALUES (?, '{\"width\":1920,\"height\":1080}', 1, 0, ?, ?)";
        return insertAndReturnId(sql, name, Timestamp.valueOf(updateTime), Timestamp.valueOf(updateTime));
    }

    private void insertComponent(long pageId, String uid) throws Exception {
        String sql = "INSERT INTO viz_component (page_id, uid, comp_type, name, x, y, w, h, z_index, sort_no) "
                + "VALUES (?, ?, 'BAR', '柱状图', 0, 0, 100, 100, 0, 0)";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, pageId);
            statement.setString(2, uid);
            statement.executeUpdate();
        }
    }

    private void insertTemplate(String name) throws Exception {
        String sql = "INSERT INTO viz_template (name, type, snapshot_json, datasets_json, builtin, status, use_count) "
                + "VALUES (?, 'PAGE', '{\"schemaVersion\":1}', '[]', 0, 1, 0)";
        insertAndReturnId(sql, name);
    }

    private void insertShare(long pageId) throws Exception {
        String sql = "INSERT INTO viz_share (page_id, version_id, token, access_mode, enabled, view_count) "
                + "VALUES (?, 1, ?, 'PUBLIC', 1, 0)";
        insertAndReturnId(sql, pageId, "wb-token-" + System.nanoTime());
    }

    private long insertAndReturnId(String sql, Object... args) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, new String[]{"id"})) {
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
        }
        throw new IllegalStateException("插入数据失败，未返回主键");
    }
}
