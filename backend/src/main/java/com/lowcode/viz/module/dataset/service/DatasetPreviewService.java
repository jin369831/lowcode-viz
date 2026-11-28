package com.lowcode.viz.module.dataset.service;

import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.datasource.service.DataSourceService;
import com.lowcode.viz.module.dataset.dto.ComponentFilterRequest;
import com.lowcode.viz.module.dataset.dto.DatasetPreviewRequest;
import com.lowcode.viz.module.dataset.dto.FilterRuleRequest;
import com.lowcode.viz.module.dataset.entity.DsDataset;
import com.lowcode.viz.module.dataset.entity.DsDatasetField;
import com.lowcode.viz.module.dataset.entity.DsDatasetParam;
import com.lowcode.viz.module.dataset.filter.ComponentFilterEvaluator;
import com.lowcode.viz.module.dataset.filter.DatasetFilterEvaluator;
import com.lowcode.viz.module.dataset.vo.DatasetPreviewColumnVO;
import com.lowcode.viz.module.dataset.vo.DatasetPreviewVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 数据集预览服务：执行已校验的 SELECT，绑定参数并返回最多 200 行。
 *
 * <p>关键约束：</p>
 * <ul>
 *     <li>SQL 必须通过 {@link SqlSafetyValidator}；</li>
 *     <li>参数只通过 JDBC 占位符绑定，绝不拼接进 SQL；</li>
 *     <li>查询超时 15 秒、最多读取 201 行用于判断是否截断；</li>
 *     <li>异常统一转换为「数据集执行失败：<简短原因>」，不返回堆栈。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DatasetPreviewService {

    /** 单次预览最多返回的行数 */
    private static final int MAX_ROWS = 200;

    /** 过滤前最多读取的行数（先查 500 行，再过滤，最后截断 200 行） */
    private static final int MAX_QUERY_ROWS = 500;

    /** 查询超时（秒） */
    private static final int QUERY_TIMEOUT_SECONDS = 15;

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final DataSourceService dataSourceService;

    private final DatasetService datasetService;

    private final SqlSafetyValidator sqlSafetyValidator;

    private final DatasetFilterEvaluator filterEvaluator;

    private final ComponentFilterEvaluator componentFilterEvaluator;

    /** 即时预览：不落库，参数统一按字符串处理 */
    public DatasetPreviewVO previewTemporary(DatasetPreviewRequest request) {
        SqlSafetyValidator.CheckResult check = sqlSafetyValidator.validate(request.getSqlText());
        Map<String, String> values = request.getParams() == null ? Map.of() : request.getParams();
        try (Connection connection = dataSourceService.openConnection(request.getDatasourceId())) {
            return execute(connection, check, List.of(), List.of(), values,
                    request.getFilterRules(), request.getComponentFilters());
        } catch (SQLException e) {
            log.warn("数据集预览执行失败: datasourceId={}, error={}", request.getDatasourceId(), e.getMessage());
            throw new BusinessException("数据集执行失败：" + brief(e));
        }
    }

    /**
     * 已保存数据集的预览：按字段/参数元数据绑定的类型与默认值执行。
     *
     * @param overrideRules 可选过滤规则覆盖（数据集编辑页在保存前试过滤）；为 null 时使用已保存规则
     */
    public DatasetPreviewVO previewDataset(Long id, Map<String, String> inputParams,
                                           List<FilterRuleRequest> overrideRules) {
        return previewDataset(id, inputParams, overrideRules, null);
    }

    /**
     * 已保存数据集的预览，可选追加组件级过滤条件。
     *
     * @param componentFilters 组件条件，在数据集规则之后叠加；为 null 表示不过滤
     */
    public DatasetPreviewVO previewDataset(Long id, Map<String, String> inputParams,
                                           List<FilterRuleRequest> overrideRules,
                                           List<ComponentFilterRequest> componentFilters) {
        DsDataset dataset = datasetService.requireDataset(id);
        SqlSafetyValidator.CheckResult check = sqlSafetyValidator.validate(dataset.getSqlText());
        List<DsDatasetParam> params = datasetService.listParams(id);
        List<DsDatasetField> fields = datasetService.listFields(id);
        List<FilterRuleRequest> filterRules;
        if (overrideRules == null) {
            filterRules = filterEvaluator.readRules(dataset.getFilterRules());
        } else {
            filterEvaluator.validateRules(overrideRules);
            filterRules = overrideRules;
        }

        Map<String, String> values = new HashMap<>();
        for (DsDatasetParam param : params) {
            if (param.getDefaultValue() != null) {
                values.put(param.getParamName(), param.getDefaultValue());
            }
        }
        if (inputParams != null) {
            inputParams.forEach((key, value) -> {
                if (value != null) {
                    values.put(key, value);
                }
            });
        }
        try (Connection connection = dataSourceService.openConnection(dataset.getDatasourceId())) {
            return execute(connection, check, params, fields, values, filterRules, componentFilters);
        } catch (SQLException e) {
            log.warn("数据集预览执行失败: datasetId={}, error={}", id, e.getMessage());
            throw new BusinessException("数据集执行失败：" + brief(e));
        }
    }

    /**
     * 执行查询并组装预览结果。
     *
     * @param paramsMeta 参数元数据（即时预览时为空，按字符串绑定）
     * @param fields     字段元数据（用于 label/dataType 覆盖）
     * @param values     参数值
     * @param rules      数据过滤规则（为空表示不过滤）
     * @param componentFilters 组件级过滤条件（在数据集规则之后叠加，为空表示不过滤）
     */
    private DatasetPreviewVO execute(Connection connection, SqlSafetyValidator.CheckResult check,
                                     List<DsDatasetParam> paramsMeta, List<DsDatasetField> fields,
                                     Map<String, String> values, List<FilterRuleRequest> rules,
                                     List<ComponentFilterRequest> componentFilters) throws SQLException {
        Map<String, DsDatasetParam> paramByName = new HashMap<>();
        for (DsDatasetParam param : paramsMeta) {
            paramByName.put(param.getParamName(), param);
        }
        Map<String, String> labelByName = new HashMap<>();
        Map<String, String> typeByName = new HashMap<>();
        for (DsDatasetField field : fields) {
            if (StringUtils.hasText(field.getColumnLabel())) {
                labelByName.put(field.getColumnName(), field.getColumnLabel());
            }
            if (StringUtils.hasText(field.getDataType())) {
                typeByName.put(field.getColumnName(), field.getDataType());
            }
        }

        long start = System.currentTimeMillis();
        List<DatasetPreviewColumnVO> columns = new ArrayList<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        List<String> columnNames = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement(check.executableSql())) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            statement.setMaxRows(MAX_QUERY_ROWS);
            bindParameters(statement, check.paramNames(), paramByName, values);

            try (ResultSet resultSet = statement.executeQuery()) {
                ResultSetMetaData metaData = resultSet.getMetaData();
                columnNames = resolveColumnNames(metaData);
                for (int i = 1; i <= columnNames.size(); i++) {
                    String name = columnNames.get(i - 1);
                    String base = metaData.getColumnLabel(i);
                    if (!StringUtils.hasText(base)) {
                        base = metaData.getColumnName(i);
                    }
                    columns.add(new DatasetPreviewColumnVO(name,
                            labelByName.getOrDefault(base, name),
                            typeByName.getOrDefault(base, inferDataType(metaData.getColumnType(i)))));
                }

                while (resultSet.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (int i = 1; i <= columnNames.size(); i++) {
                        row.put(columnNames.get(i - 1), convertValue(resultSet.getObject(i)));
                    }
                    rows.add(row);
                }
            }
        }

        // 先记录过滤前行数，再按「数据集规则 → 组件条件」叠加，最后截断到 200 行
        int totalRows = rows.size();
        List<Map<String, Object>> filtered = (rules == null || rules.isEmpty())
                ? rows : filterEvaluator.filter(rules, rows);
        // 组件条件只能进一步缩小数据集口径，不能放宽
        filtered = componentFilterEvaluator.filter(componentFilters, filtered, columnNames);
        boolean truncated = filtered.size() > MAX_ROWS;
        List<Map<String, Object>> returned = truncated
                ? new ArrayList<>(filtered.subList(0, MAX_ROWS)) : filtered;

        DatasetPreviewVO vo = new DatasetPreviewVO();
        vo.setColumns(columns);
        vo.setRows(returned);
        vo.setRowCount(returned.size());
        vo.setTotalRows(totalRows);
        vo.setReturnedRows(returned.size());
        vo.setTruncated(truncated);
        vo.setElapsedMs(System.currentTimeMillis() - start);
        return vo;
    }

    /** 列名去重：重名列自动追加 _2、_3 ... */
    private List<String> resolveColumnNames(ResultSetMetaData metaData) throws SQLException {
        List<String> names = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (int i = 1; i <= metaData.getColumnCount(); i++) {
            String base = metaData.getColumnLabel(i);
            if (!StringUtils.hasText(base)) {
                base = metaData.getColumnName(i);
            }
            if (!StringUtils.hasText(base)) {
                base = "col" + i;
            }
            base = base.trim();
            String unique = base;
            int suffix = 2;
            while (!used.add(unique)) {
                unique = base + "_" + suffix;
                suffix++;
            }
            names.add(unique);
        }
        return names;
    }

    /** 按类型绑定参数：STRING 直传、NUMBER 转 BigDecimal、DATE 转日期类型 */
    private void bindParameters(PreparedStatement statement, List<String> names,
                                Map<String, DsDatasetParam> paramByName, Map<String, String> values)
            throws SQLException {
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            DsDatasetParam meta = paramByName.get(name);
            String raw = values.get(name);
            if (!StringUtils.hasText(raw) && meta != null) {
                raw = meta.getDefaultValue();
            }
            boolean required = meta != null && meta.getRequired() != null && meta.getRequired() == 1;

            if (!StringUtils.hasText(raw)) {
                if (required) {
                    throw new BusinessException("缺少必填参数：" + name);
                }
                statement.setString(i + 1, null);
                continue;
            }
            String type = meta == null || !StringUtils.hasText(meta.getParamType())
                    ? "STRING" : meta.getParamType().trim().toUpperCase();
            switch (type) {
                case "NUMBER" -> {
                    try {
                        statement.setBigDecimal(i + 1, new BigDecimal(raw.trim()));
                    } catch (NumberFormatException e) {
                        throw new BusinessException("参数 " + name + " 的值不是合法数字");
                    }
                }
                case "DATE" -> bindDate(statement, i + 1, name, raw.trim());
                default -> statement.setString(i + 1, raw);
            }
        }
    }

    /** 日期参数：支持 yyyy-MM-dd 与 yyyy-MM-dd HH:mm:ss 两种格式 */
    private void bindDate(PreparedStatement statement, int index, String name, String raw) throws SQLException {
        if (raw.length() > 10) {
            try {
                statement.setTimestamp(index, Timestamp.valueOf(raw));
                return;
            } catch (IllegalArgumentException ignored) {
                // 继续尝试其他格式
            }
        }
        try {
            statement.setDate(index, java.sql.Date.valueOf(LocalDate.parse(raw)));
        } catch (DateTimeParseException e) {
            throw new BusinessException("参数 " + name + " 的日期格式不正确，应为 yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss");
        }
    }

    /** JDBC 类型 → 前端数据类型 */
    private String inferDataType(int sqlType) {
        return switch (sqlType) {
            case Types.BIT, Types.BOOLEAN -> "boolean";
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT,
                 Types.FLOAT, Types.REAL, Types.DOUBLE, Types.NUMERIC, Types.DECIMAL -> "number";
            case Types.DATE, Types.TIME, Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE -> "date";
            default -> "string";
        };
    }

    /** JDBC 值 → JSON 友好值：日期格式化、二进制 Base64、大文本转字符串 */
    private Object convertValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Timestamp timestamp) {
            return DATE_TIME_FORMATTER.format(timestamp.toLocalDateTime());
        }
        if (value instanceof java.sql.Date date) {
            return DATE_FORMATTER.format(date.toLocalDate());
        }
        if (value instanceof java.sql.Time time) {
            return TIME_FORMATTER.format(time.toLocalTime());
        }
        if (value instanceof LocalDateTime dateTime) {
            return DATE_TIME_FORMATTER.format(dateTime);
        }
        if (value instanceof LocalDate date) {
            return DATE_FORMATTER.format(date);
        }
        if (value instanceof LocalTime time) {
            return TIME_FORMATTER.format(time);
        }
        if (value instanceof byte[] bytes) {
            return Base64.getEncoder().encodeToString(bytes);
        }
        if (value instanceof Clob clob) {
            try {
                return clob.getSubString(1, (int) clob.length());
            } catch (SQLException e) {
                return null;
            }
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return value;
    }

    /** 异常摘要：单行、最多 200 字符，不回显堆栈 */
    private String brief(SQLException e) {
        String message = e.getMessage();
        if (!StringUtils.hasText(message)) {
            return "数据库执行异常";
        }
        String normalized = message.replaceAll("\\s+", " ").trim();
        return normalized.length() > 200 ? normalized.substring(0, 200) + "..." : normalized;
    }
}
