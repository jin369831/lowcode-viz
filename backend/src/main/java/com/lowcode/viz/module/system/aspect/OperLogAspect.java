package com.lowcode.viz.module.system.aspect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.web.RequestUtils;
import com.lowcode.viz.module.system.entity.SysOperLog;
import com.lowcode.viz.module.system.service.OperLogService;
import com.lowcode.viz.security.SecurityUtils;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 操作日志切面：在标注 {@link OperLog} 的接口执行完成后写 sys_oper_log。
 * <p>方法执行结束后才写（此时业务事务已提交），写库失败只 warn，不影响接口返回。
 * 密码类参数统一替换为 ******，参数与响应各截断 2000 字符。</p>
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperLogAspect {

    /** 匹配 JSON 中的密码字段，保留键名替换值 */
    private static final Pattern PASSWORD_PATTERN = Pattern.compile(
            "(?i)(\"[^\"]*password[^\"]*\"\\s*:\\s*)\"(?:[^\"\\\\]|\\\\.)*\"");

    private static final String MASKED = "\"******\"";

    private final ObjectMapper objectMapper;

    private final OperLogService operLogService;

    @Around("@annotation(operLog)")
    public Object around(ProceedingJoinPoint joinPoint, OperLog operLog) throws Throwable {
        long start = System.currentTimeMillis();
        Object result = null;
        Throwable error = null;
        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable throwable) {
            error = throwable;
            throw throwable;
        } finally {
            saveLog(joinPoint, operLog, result, error, System.currentTimeMillis() - start);
        }
    }

    private void saveLog(ProceedingJoinPoint joinPoint, OperLog operLog, Object result, Throwable error, long costMs) {
        try {
            HttpServletRequest request = RequestUtils.currentRequest().orElse(null);
            SysOperLog record = new SysOperLog();
            record.setTitle(RequestUtils.truncate(operLog.title(), 64));
            record.setBusinessType(operLog.type().name());
            record.setMethod(RequestUtils.truncate(
                    joinPoint.getSignature().getDeclaringType().getSimpleName() + "#" + joinPoint.getSignature().getName(), 255));
            if (request != null) {
                record.setRequestMethod(request.getMethod());
                record.setRequestUri(RequestUtils.truncate(request.getRequestURI(), 255));
            }
            record.setOperName(RequestUtils.truncate(SecurityUtils.getCurrentUsername().orElse("anonymous"), 64));
            record.setOperIp(RequestUtils.clientIp(request));
            record.setOperParam(truncate(maskPassword(serializeArgs(joinPoint.getArgs()))));
            record.setJsonResult(truncate(serializeResult(result)));
            record.setStatus(error == null ? 0 : 1);
            record.setErrorMsg(error == null ? null
                    : RequestUtils.truncate(error.getMessage() == null ? error.getClass().getSimpleName()
                    : error.getMessage(), 500));
            record.setCostMs(costMs);
            record.setOperTime(LocalDateTime.now());
            operLogService.record(record);
        } catch (Exception e) {
            log.warn("操作日志记录失败: title={}, error={}", operLog.title(), e.getMessage());
        }
    }

    /** 序列化请求参数：跳过 Servlet 对象，密码字段脱敏 */
    private String serializeArgs(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        List<Object> serializable = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null || arg instanceof ServletRequest || arg instanceof ServletResponse) {
                continue;
            }
            serializable.add(arg);
        }
        if (serializable.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(serializable);
        } catch (Exception e) {
            return "参数序列化失败";
        }
    }

    /** 序列化响应体，null 表示空 */
    private String serializeResult(Object result) {
        if (result == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(result);
        } catch (Exception e) {
            return "响应序列化失败";
        }
    }

    /** 密码字段值替换为 ****** */
    private String maskPassword(String json) {
        if (json == null) {
            return null;
        }
        return PASSWORD_PATTERN.matcher(json).replaceAll("$1" + MASKED);
    }

    private String truncate(String value) {
        return RequestUtils.truncate(value, OperLogService.MAX_CONTENT_LENGTH);
    }
}
