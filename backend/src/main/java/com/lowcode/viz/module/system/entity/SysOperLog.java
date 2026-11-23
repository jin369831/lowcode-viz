package com.lowcode.viz.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 操作日志：由 @OperLog 切面在接口执行后写入。
 */
@Getter
@Setter
@TableName("sys_oper_log")
public class SysOperLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 模块标题，取自注解 */
    private String title;

    /** OTHER/INSERT/UPDATE/DELETE/GRANT/EXPORT/IMPORT */
    private String businessType;

    /** 类名#方法名 */
    private String method;

    /** GET/POST/PUT/DELETE */
    private String requestMethod;

    /** 请求路径 */
    private String requestUri;

    /** 操作人，未登录为 anonymous */
    private String operName;

    /** 客户端 IP */
    private String operIp;

    /** 请求参数 JSON，密码字段已替换为 ****** */
    private String operParam;

    /** 响应体，截断 2000 */
    private String jsonResult;

    /** 0-成功，1-失败 */
    private Integer status;

    /** 失败异常摘要 */
    private String errorMsg;

    /** 耗时（毫秒） */
    private Long costMs;

    private LocalDateTime operTime;
}
