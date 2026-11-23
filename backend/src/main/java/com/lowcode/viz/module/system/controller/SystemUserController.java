package com.lowcode.viz.module.system.controller;

import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.dto.StatusRequest;
import com.lowcode.viz.common.enums.BusinessType;
import com.lowcode.viz.module.system.dto.ResetPasswordRequest;
import com.lowcode.viz.module.system.dto.UserCreateRequest;
import com.lowcode.viz.module.system.dto.UserUpdateRequest;
import com.lowcode.viz.module.system.service.SysUserService;
import com.lowcode.viz.module.system.vo.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统用户管理接口（权限码 system:user:*）。
 */
@Tag(name = "系统-用户管理")
@RestController
@RequestMapping("/api/system/users")
@RequiredArgsConstructor
public class SystemUserController {

    private final SysUserService sysUserService;

    /** 分页查询用户 */
    @Operation(summary = "用户分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<PageResult<UserVO>> page(@RequestParam(defaultValue = "1") long pageNum,
                                           @RequestParam(defaultValue = "10") long pageSize,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) Integer status) {
        return Result.success(sysUserService.page(pageNum, pageSize, keyword, status));
    }

    /** 新增用户 */
    @Operation(summary = "新增用户")
    @PostMapping
    @PreAuthorize("hasAuthority('system:user:add')")
    @OperLog(title = "新增用户", type = BusinessType.INSERT)
    public Result<UserVO> create(@Valid @RequestBody UserCreateRequest request) {
        return Result.success(sysUserService.create(request));
    }

    /** 编辑用户（不含用户名、密码） */
    @Operation(summary = "编辑用户")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:user:edit')")
    @OperLog(title = "编辑用户", type = BusinessType.UPDATE)
    public Result<UserVO> update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request) {
        return Result.success(sysUserService.update(id, request));
    }

    /** 删除用户（逻辑删除） */
    @Operation(summary = "删除用户")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system:user:remove')")
    @OperLog(title = "删除用户", type = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable Long id) {
        sysUserService.delete(id);
        return Result.success();
    }

    /** 重置密码 */
    @Operation(summary = "重置密码")
    @PutMapping("/{id}/password")
    @PreAuthorize("hasAuthority('system:user:resetPwd')")
    @OperLog(title = "重置用户密码", type = BusinessType.UPDATE)
    public Result<Void> resetPassword(@PathVariable Long id,
                                      @Valid @RequestBody ResetPasswordRequest request) {
        sysUserService.resetPassword(id, request.getPassword());
        return Result.success();
    }

    /** 启停用户 */
    @Operation(summary = "启用/禁用用户")
    @PutMapping("/{id}/status")
    @PreAuthorize("hasAuthority('system:user:edit')")
    @OperLog(title = "启用/禁用用户", type = BusinessType.UPDATE)
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        sysUserService.updateStatus(id, request.getStatus());
        return Result.success();
    }
}
