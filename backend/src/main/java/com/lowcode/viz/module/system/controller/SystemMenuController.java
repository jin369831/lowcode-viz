package com.lowcode.viz.module.system.controller;

import com.lowcode.viz.common.Result;
import com.lowcode.viz.module.system.service.MenuService;
import com.lowcode.viz.module.system.vo.MenuNodeVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 系统菜单接口（权限码 system:menu:list）。
 */
@Tag(name = "系统-菜单管理")
@RestController
@RequestMapping("/api/system/menus")
@RequiredArgsConstructor
public class SystemMenuController {

    private final MenuService menuService;

    /** 全量菜单树 */
    @Operation(summary = "菜单树")
    @GetMapping
    @PreAuthorize("hasAuthority('system:menu:list')")
    public Result<List<MenuNodeVO>> tree() {
        return Result.success(menuService.tree());
    }
}
