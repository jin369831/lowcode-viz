package com.lowcode.viz.common;

/**
 * 业务响应码与默认提示信息常量。
 * <p>除成功码 0 外，其余 code 与 HTTP 状态码保持一致，便于前端统一拦截处理。</p>
 */
public final class ResultCode {

    public static final int SUCCESS = 0;
    public static final int BAD_REQUEST = 400;
    public static final int UNAUTHORIZED = 401;
    public static final int FORBIDDEN = 403;
    public static final int INTERNAL_ERROR = 500;

    /** 契约约定：成功提示信息固定为 ok */
    public static final String MSG_SUCCESS = "ok";
    public static final String MSG_BAD_REQUEST = "请求参数错误";
    public static final String MSG_UNAUTHORIZED = "未认证或登录已过期";
    public static final String MSG_FORBIDDEN = "没有访问权限";
    public static final String MSG_INTERNAL_ERROR = "服务器内部错误";

    private ResultCode() {
    }
}
