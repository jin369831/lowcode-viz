package com.lowcode.viz.common;

import lombok.Getter;
import lombok.Setter;

/**
 * 统一响应结果。
 * <p>成功时 HTTP 200 且 code=0；失败时 code 与 HTTP 状态码保持一致（401/403/500 等）。</p>
 *
 * @param <T> 业务数据类型
 */
@Getter
@Setter
public class Result<T> {

    /** 业务码：0 表示成功 */
    private int code;

    /** 提示信息 */
    private String message;

    /** 业务数据 */
    private T data;

    public Result() {
    }

    public Result(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> Result<T> success() {
        return success(null);
    }

    public static <T> Result<T> success(T data) {
        return new Result<>(ResultCode.SUCCESS, ResultCode.MSG_SUCCESS, data);
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null);
    }

    public static <T> Result<T> fail(String message) {
        return fail(ResultCode.BAD_REQUEST, message);
    }
}
