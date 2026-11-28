package com.lowcode.viz.module.dataset.filter;

import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.dataset.dto.ComponentFilterRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 组件级过滤条件求值器：对数据集查询结果再追加 AND 条件（如「华东的柱图」）。
 *
 * <p>约束（契约 P1 组件过滤 §1）：</p>
 * <ul>
 *     <li>最多 10 条，多条之间 AND；</li>
 *     <li>字段按 SQL 结果列名匹配，不区分大小写；字段不存在直接 400；</li>
 *     <li>EQ/NE 与大小比较优先按数值，否则按字符串（忽略大小写）；</li>
 *     <li>CONTAINS/STARTS_WITH/ENDS_WITH 仅字符串且忽略大小写；</li>
 *     <li>IN 用英文逗号分隔（最多 20 个值），忽略大小写；</li>
 *     <li>比较值非法（如数字列传了非数字）视为该行不匹配，不报错。</li>
 * </ul>
 *
 * <p>本类与 {@link DatasetFilterEvaluator} 分工：后者是数据集口径（表达式引擎），
 * 本类只处理组件上的简单条件，叠加顺序为「数据集规则 → 组件条件 → 截断」。</p>
 */
@Slf4j
@Component
public class ComponentFilterEvaluator {

    /** 单个组件最多允许的过滤条件数 */
    public static final int MAX_FILTERS = 10;

    /** 字段名最大长度 */
    public static final int MAX_FIELD_LENGTH = 64;

    /** 过滤值最大长度 */
    public static final int MAX_VALUE_LENGTH = 200;

    /** IN 最多支持的值个数 */
    public static final int MAX_IN_VALUES = 20;

    /** 支持的操作符 */
    private static final Set<String> OPERATORS = Set.of(
            "EQ", "NE", "GT", "GE", "LT", "LE",
            "CONTAINS", "STARTS_WITH", "ENDS_WITH",
            "IN", "IS_NULL", "NOT_NULL");

    /**
     * 校验条件本身（条数、字段名、操作符、值长度）。
     * 查看端从分享快照读取的条件也会走这里，避免脏快照绕过限制。
     */
    public void validate(List<ComponentFilterRequest> filters) {
        if (filters == null || filters.isEmpty()) {
            return;
        }
        if (filters.size() > MAX_FILTERS) {
            throw new BusinessException("组件过滤条件最多 " + MAX_FILTERS + " 条");
        }
        for (ComponentFilterRequest filter : filters) {
            if (filter == null) {
                throw new BusinessException("组件过滤条件错误：条件不能为空");
            }
            String field = filter.getField() == null ? "" : filter.getField().trim();
            if (field.isEmpty()) {
                throw new BusinessException("组件过滤条件错误：字段不能为空");
            }
            if (field.length() > MAX_FIELD_LENGTH) {
                throw new BusinessException("组件过滤条件错误：字段名不能超过 " + MAX_FIELD_LENGTH + " 个字符");
            }
            String op = normalizeOp(filter.getOp());
            if (op.isEmpty()) {
                throw new BusinessException("组件过滤条件错误：操作符不能为空");
            }
            if (!OPERATORS.contains(op)) {
                throw new BusinessException("组件过滤条件错误：不支持的操作符「" + filter.getOp() + "」");
            }
            String value = filter.getValue();
            if (value != null && value.length() > MAX_VALUE_LENGTH) {
                throw new BusinessException("组件过滤条件错误：过滤值不能超过 " + MAX_VALUE_LENGTH + " 个字符");
            }
            if ("IN".equals(op) && value != null && inValues(value).size() > MAX_IN_VALUES) {
                throw new BusinessException("组件过滤条件错误：IN 最多支持 " + MAX_IN_VALUES + " 个值");
            }
        }
    }

    /**
     * 按 AND 过滤行。
     *
     * @param filters 组件条件，空表示不过滤
     * @param rows    数据集规则过滤后的行
     * @param columns 查询结果列名（用于校验字段是否存在，即使结果为空也能报错）
     * @return 过滤后的行（保持原顺序）
     */
    public List<Map<String, Object>> filter(List<ComponentFilterRequest> filters,
                                            List<Map<String, Object>> rows,
                                            List<String> columns) {
        if (rows == null) {
            rows = List.of();
        }
        if (filters == null || filters.isEmpty()) {
            return rows;
        }
        validate(filters);

        Map<String, String> keyByLower = new HashMap<>();
        if (columns != null) {
            for (String column : columns) {
                if (column != null) {
                    keyByLower.putIfAbsent(column.toLowerCase(Locale.ROOT), column);
                }
            }
        }

        List<Resolved> resolved = new ArrayList<>();
        for (ComponentFilterRequest filter : filters) {
            String field = filter.getField().trim();
            String key = keyByLower.get(field.toLowerCase(Locale.ROOT));
            if (key == null) {
                throw new BusinessException("组件过滤条件错误：字段「" + field + "」不存在");
            }
            resolved.add(new Resolved(key, normalizeOp(filter.getOp()), filter.getValue()));
        }

        if (rows.isEmpty()) {
            return rows;
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            boolean matched = true;
            for (Resolved condition : resolved) {
                if (!matches(condition, row.get(condition.key()))) {
                    matched = false;
                    break;
                }
            }
            if (matched) {
                result.add(row);
            }
        }
        return result;
    }

    /** 单条条件匹配 */
    private boolean matches(Resolved condition, Object raw) {
        String op = condition.op();
        if ("IS_NULL".equals(op)) {
            return raw == null;
        }
        if ("NOT_NULL".equals(op)) {
            return raw != null;
        }
        if (raw == null || condition.value() == null) {
            // 除空值判断外，null 一律视为不匹配，避免把空值当 0/空串
            return false;
        }
        String value = condition.value();
        return switch (op) {
            case "EQ" -> equalsValue(raw, value);
            case "NE" -> !equalsValue(raw, value);
            case "GT", "GE", "LT", "LE" -> {
                Integer cmp = compare(raw, value);
                if (cmp == null) {
                    yield false;
                }
                yield switch (op) {
                    case "GT" -> cmp > 0;
                    case "GE" -> cmp >= 0;
                    case "LT" -> cmp < 0;
                    default -> cmp <= 0;
                };
            }
            case "CONTAINS" -> text(raw).toLowerCase(Locale.ROOT)
                    .contains(value.toLowerCase(Locale.ROOT));
            case "STARTS_WITH" -> text(raw).toLowerCase(Locale.ROOT)
                    .startsWith(value.toLowerCase(Locale.ROOT));
            case "ENDS_WITH" -> text(raw).toLowerCase(Locale.ROOT)
                    .endsWith(value.toLowerCase(Locale.ROOT));
            case "IN" -> inValues(value).stream().anyMatch(item -> equalsValue(raw, item));
            default -> false;
        };
    }

    /** 等于：两侧都能转数字时按数值，否则按字符串忽略大小写 */
    private boolean equalsValue(Object raw, String value) {
        BigDecimal left = toNumber(raw);
        BigDecimal right = toNumber(value);
        if (left != null && right != null) {
            return left.compareTo(right) == 0;
        }
        return text(raw).equalsIgnoreCase(value);
    }

    /**
     * 比较：两侧都能转数字时按数值；数字列 + 非法数字值返回 null（不匹配）；
     * 其余按字符串字典序（忽略大小写）。
     */
    private Integer compare(Object raw, String value) {
        BigDecimal left = toNumber(raw);
        BigDecimal right = toNumber(value);
        if (left != null && right != null) {
            return Integer.signum(left.compareTo(right));
        }
        if (raw instanceof Number) {
            return null;
        }
        return Integer.signum(text(raw).compareToIgnoreCase(value));
    }

    /** 尝试转数字；字符串仅在可完整解析时视为数字 */
    private BigDecimal toNumber(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            try {
                return new BigDecimal(number.toString());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (value instanceof String text) {
            String trimmed = text.trim();
            if (trimmed.isEmpty()) {
                return null;
            }
            try {
                return new BigDecimal(trimmed);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private String text(Object value) {
        return value instanceof BigDecimal decimal
                ? decimal.stripTrailingZeros().toPlainString()
                : String.valueOf(value);
    }

    private String normalizeOp(String op) {
        return op == null ? "" : op.trim().toUpperCase(Locale.ROOT);
    }

    /** IN 值拆分：英文逗号分隔、去空白、丢弃空项 */
    private List<String> inValues(String value) {
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }

    private record Resolved(String key, String op, String value) {
    }
}
