package com.lowcode.viz.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 登录日志：登录成功/失败都记录，不含密码。
 */
@Getter
@Setter
@TableName("sys_login_log")
public class SysLoginLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 登录名（失败时记录输入值） */
    private String username;

    /** 客户端 IP */
    private String ip;

    /** 浏览器 UA，截断 512 */
    private String userAgent;

    /** 0-成功，1-失败 */
    private Integer status;

    /** 成功「登录成功」，失败为业务提示 */
    private String message;

    private LocalDateTime loginTime;
}
