package com.lowcode.viz.common.util;

import com.lowcode.viz.common.BusinessException;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 时间解析工具：日志查询的 beginTime/endTime 使用 yyyy-MM-dd HH:mm:ss。
 */
public final class TimeUtils {

    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    public static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern(DATE_TIME_PATTERN);

    private TimeUtils() {
    }

    /** 解析可空时间参数；非法格式抛 400 */
    public static LocalDateTime parseOptional(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.trim(), DATE_TIME_FORMATTER);
        } catch (DateTimeParseException e) {
            throw new BusinessException("时间格式不正确，应为 " + DATE_TIME_PATTERN);
        }
    }

    /** 解析查询结束时间：只传日期时补齐到当天 23:59:59 */
    public static LocalDateTime parseEndOptional(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        String value = text.trim();
        if (value.length() == 10) {
            try {
                return LocalDate.parse(value).atTime(23, 59, 59);
            } catch (DateTimeParseException ignored) {
                // 交给统一解析报错
            }
        }
        return parseOptional(value);
    }
}
