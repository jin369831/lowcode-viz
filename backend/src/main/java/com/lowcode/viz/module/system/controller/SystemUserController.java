package com.lowcode.viz.module.system.controller;

import com.lowcode.viz.common.Result;
import com.lowcode.viz.module.system.entity.SysUser;
import com.lowcode.viz.module.system.service.SysUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 系统用户管理接口（方法级权限：仅 ADMIN 可访问）。
 */
@RestController
@RequestMapping("/api/system/users")
@RequiredArgsConstructor
public class SystemUserController {

    private final SysUserService sysUserService;

    /** 用户列表；密码字段由 SysUser 上的 @JsonIgnore 保证不返回 */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<SysUser>> list() {
        return Result.success(sysUserService.listAll());
    }
}
