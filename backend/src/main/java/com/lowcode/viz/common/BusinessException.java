package com.lowcode.viz.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 业务异常：同时携带业务码与 HTTP 状态码，由 {@link GlobalExceptionHandler} 统一转换为 Result。
 */
@Getter
public class BusinessException extends RuntimeException {

    /** 业务码 */
    private final int code;

    /** 需要返回的 HTTP 状态码 */
    private final HttpStatus httpStatus;

    /** 默认按 HTTP 400 处理 */
    public BusinessException(String message) {
        this(ResultCode.BAD_REQUEST, HttpStatus.BAD_REQUEST, message);
    }

    public BusinessException(int code, String message) {
        this(code, resolveHttpStatus(code), message);
    }

    public BusinessException(int code, HttpStatus httpStatus, String message) {
        super(message);
        this.code = code;
        this.httpStatus = httpStatus;
    }

    /** 401：未认证 / 登录失败 */
    public static BusinessException unauthorized(String message) {
        return new BusinessException(ResultCode.UNAUTHORIZED, HttpStatus.UNAUTHORIZED, message);
    }

    /** 403：无访问权限 */
    public static BusinessException forbidden(String message) {
        return new BusinessException(ResultCode.FORBIDDEN, HttpStatus.FORBIDDEN, message);
    }

    private static HttpStatus resolveHttpStatus(int code) {
        HttpStatus status = HttpStatus.resolve(code);
        return status != null ? status : HttpStatus.BAD_REQUEST;
    }
}
