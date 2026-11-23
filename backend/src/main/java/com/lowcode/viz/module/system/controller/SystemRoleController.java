package com.lowcode.viz.module.system.controller;

import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.enums.BusinessType;
import com.lowcode.viz.module.system.dto.RoleCreateRequest;
import com.lowcode.viz.module.system.dto.RoleMenuRequest;
import com.lowcode.viz.module.system.dto.RoleUpdateRequest;
import com.lowcode.viz.module.system.service.MenuService;
import com.lowcode.viz.module.system.service.SysRoleService;
import com.lowcode.viz.module.system.vo.RoleOptionVO;
import com.lowcode.viz.module.system.vo.RoleVO;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 系统角色管理接口（权限码 system:role:*）。
 */
@Tag(name = "系统-角色管理")
@RestController
@RequestMapping("/api/system/roles")
@RequiredArgsConstructor
public class SystemRoleController {

    private final SysRoleService sysRoleService;

    private final MenuService menuService;

    /** 全量角色列表 */
    @Operation(summary = "角色列表")
    @GetMapping
    @PreAuthorize("hasAuthority('system:role:list')")
    public Result<List<RoleVO>> list() {
        return Result.success(sysRoleService.listAll());
    }

    /** 角色下拉选项：登录即可访问 */
    @Operation(summary = "角色下拉选项")
    @GetMapping("/options")
    public Result<List<RoleOptionVO>> options() {
        return Result.success(sysRoleService.options());
    }

    /** 新增角色 */
    @Operation(summary = "新增角色")
    @PostMapping
    @PreAuthorize("hasAuthority('system:role:add')")
    @OperLog(title = "新增角色", type = BusinessType.INSERT)
    public Result<RoleVO> create(@Valid @RequestBody RoleCreateRequest request) {
        return Result.success(sysRoleService.create(request));
    }

    /** 编辑角色 */
    @Operation(summary = "编辑角色")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:role:edit')")
    @OperLog(title = "编辑角色", type = BusinessType.UPDATE)
    public Result<RoleVO> update(@PathVariable Long id, @Valid @RequestBody RoleUpdateRequest request) {
        return Result.success(sysRoleService.update(id, request));
    }

    /** 删除角色 */
    @Operation(summary = "删除角色")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system:role:remove')")
    @OperLog(title = "删除角色", type = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable Long id) {
        sysRoleService.delete(id);
        return Result.success();
    }

    /** 角色已授权的菜单 id 列表 */
    @Operation(summary = "角色菜单授权查询")
    @GetMapping("/{id}/menus")
    @PreAuthorize("hasAuthority('system:role:list')")
    public Result<List<Long>> roleMenus(@PathVariable Long id) {
        return Result.success(menuService.roleMenuIds(id));
    }

    /** 覆盖式保存角色菜单授权 */
    @Operation(summary = "角色菜单授权")
    @PutMapping("/{id}/menus")
    @PreAuthorize("hasAuthority('system:role:edit')")
    @OperLog(title = "角色授权", type = BusinessType.GRANT)
    public Result<Void> updateRoleMenus(@PathVariable Long id, @RequestBody RoleMenuRequest request) {
        menuService.updateRoleMenus(id, request.getMenuIds());
        return Result.success();
    }
}
