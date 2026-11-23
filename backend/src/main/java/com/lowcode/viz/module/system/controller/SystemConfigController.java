package com.lowcode.viz.module.system.controller;

import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.enums.BusinessType;
import com.lowcode.viz.module.system.dto.ConfigSaveRequest;
import com.lowcode.viz.module.system.entity.SysConfig;
import com.lowcode.viz.module.system.service.ConfigService;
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
 * 参数配置接口（权限码 system:config:*）。
 */
@Tag(name = "系统-参数配置")
@RestController
@RequestMapping("/api/system/configs")
@RequiredArgsConstructor
public class SystemConfigController {

    private final ConfigService configService;

    /** 参数分页 */
    @Operation(summary = "参数配置分页")
    @GetMapping
    @PreAuthorize("hasAuthority('system:config:list')")
    public Result<PageResult<SysConfig>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) String configName,
            @RequestParam(required = false) String configKey) {
        return Result.success(configService.page(pageNum, pageSize, configName, configKey));
    }

    /** 新增参数 */
    @Operation(summary = "新增参数")
    @PostMapping
    @PreAuthorize("hasAuthority('system:config:add')")
    @OperLog(title = "新增参数", type = BusinessType.INSERT)
    public Result<SysConfig> create(@Valid @RequestBody ConfigSaveRequest request) {
        return Result.success(configService.create(request));
    }

    /** 编辑参数 */
    @Operation(summary = "编辑参数")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:config:edit')")
    @OperLog(title = "编辑参数", type = BusinessType.UPDATE)
    public Result<SysConfig> update(@PathVariable Long id, @Valid @RequestBody ConfigSaveRequest request) {
        return Result.success(configService.update(id, request));
    }

    /** 删除参数 */
    @Operation(summary = "删除参数")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system:config:remove')")
    @OperLog(title = "删除参数", type = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable Long id) {
        configService.delete(id);
        return Result.success();
    }
}
