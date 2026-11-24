package com.lowcode.viz.datasource.dialect;

import com.lowcode.viz.common.BusinessException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 数据源方言注册表：按类型编码查找方言，未注册类型统一返回 400。
 * <p>类型为空时按 MySQL 处理，兼容历史请求未传 type 的行为。</p>
 */
@Component
public class DialectRegistry {

    /** 注册顺序即提示信息中的展示顺序 */
    private final Map<String, DataSourceDialect> dialects;

    public DialectRegistry(List<DataSourceDialect> dialectList) {
        Map<String, DataSourceDialect> map = new LinkedHashMap<>();
        for (DataSourceDialect dialect : dialectList) {
            map.put(dialect.type().toUpperCase(Locale.ROOT), dialect);
        }
        // 保留注册顺序，未注册类型的提示按 MYSQL、H2 顺序展示
        this.dialects = Collections.unmodifiableMap(map);
    }

    /** 已支持的类型编码（排序后返回，便于展示与测试） */
    public List<String> supportedTypes() {
        return dialects.keySet().stream().sorted().toList();
    }

    /** 按类型编码获取方言；类型为空按 MySQL；未注册抛 400 */
    public DataSourceDialect require(String type) {
        String normalized = StringUtils.hasText(type)
                ? type.trim().toUpperCase(Locale.ROOT) : MysqlDialect.TYPE;
        DataSourceDialect dialect = dialects.get(normalized);
        if (dialect == null) {
            throw new BusinessException("不支持的数据源类型：" + type
                    + "（支持：" + String.join("、", dialects.keySet()) + "）");
        }
        return dialect;
    }
}
