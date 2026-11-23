package com.lowcode.viz.module.system.controller;

import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.Result;
import com.lowcode.viz.module.system.entity.SysLoginLog;
import com.lowcode.viz.module.system.entity.SysOperLog;
import com.lowcode.viz.module.system.service.LoginLogService;
import com.lowcode.viz.module.system.service.OperLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统日志接口：登录日志、操作日志（权限码 system:log:*）。
 */
@Tag(name = "系统-日志管理")
@RestController
@RequestMapping("/api/system/logs")
@RequiredArgsConstructor
public class SystemLogController {

    private final LoginLogService loginLogService;

    private final OperLogService operLogService;

    /** 登录日志分页 */
    @Operation(summary = "登录日志分页")
    @GetMapping("/login")
    @PreAuthorize("hasAuthority('system:log:list')")
    public Result<PageResult<SysLoginLog>> loginPage(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String beginTime,
            @RequestParam(required = false) String endTime) {
        return Result.success(loginLogService.page(pageNum, pageSize, username, status, beginTime, endTime));
    }

    /** 清空登录日志 */
    @Operation(summary = "清空登录日志")
    @DeleteMapping("/login")
    @PreAuthorize("hasAuthority('system:log:remove')")
    public Result<Void> clearLogin() {
        loginLogService.clear();
        return Result.success();
    }

    /** 操作日志分页 */
    @Operation(summary = "操作日志分页")
    @GetMapping("/oper")
    @PreAuthorize("hasAuthority('system:log:list')")
    public Result<PageResult<SysOperLog>> operPage(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String operName,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String beginTime,
            @RequestParam(required = false) String endTime) {
        return Result.success(operLogService.page(pageNum, pageSize, title, operName, status, beginTime, endTime));
    }

    /** 清空操作日志 */
    @Operation(summary = "清空操作日志")
    @DeleteMapping("/oper")
    @PreAuthorize("hasAuthority('system:log:remove')")
    public Result<Void> clearOper() {
        operLogService.clear();
        return Result.success();
    }
}
