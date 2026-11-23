package com.lowcode.viz.module.system.controller;

import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.enums.BusinessType;
import com.lowcode.viz.module.system.dto.DictDataSaveRequest;
import com.lowcode.viz.module.system.dto.DictTypeSaveRequest;
import com.lowcode.viz.module.system.entity.SysDictData;
import com.lowcode.viz.module.system.entity.SysDictType;
import com.lowcode.viz.module.system.service.DictService;
import com.lowcode.viz.module.system.vo.DictOptionVO;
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

import java.util.List;

/**
 * 系统字典接口（权限码 system:dict:*；下拉选项登录即可）。
 */
@Tag(name = "系统-字典管理")
@RestController
@RequestMapping("/api/system/dicts")
@RequiredArgsConstructor
public class SystemDictController {

    private final DictService dictService;

    /** 字典类型分页 */
    @Operation(summary = "字典类型分页")
    @GetMapping
    @PreAuthorize("hasAuthority('system:dict:list')")
    public Result<PageResult<SysDictType>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) String dictName,
            @RequestParam(required = false) String dictType,
            @RequestParam(required = false) Integer status) {
        return Result.success(dictService.page(pageNum, pageSize, dictName, dictType, status));
    }

    /** 新增字典类型 */
    @Operation(summary = "新增字典类型")
    @PostMapping
    @PreAuthorize("hasAuthority('system:dict:add')")
    @OperLog(title = "新增字典类型", type = BusinessType.INSERT)
    public Result<SysDictType> createType(@Valid @RequestBody DictTypeSaveRequest request) {
        return Result.success(dictService.createType(request));
    }

    /** 编辑字典类型 */
    @Operation(summary = "编辑字典类型")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:dict:edit')")
    @OperLog(title = "编辑字典类型", type = BusinessType.UPDATE)
    public Result<SysDictType> updateType(@PathVariable Long id, @Valid @RequestBody DictTypeSaveRequest request) {
        return Result.success(dictService.updateType(id, request));
    }

    /** 删除字典类型（级联删除数据项） */
    @Operation(summary = "删除字典类型")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system:dict:remove')")
    @OperLog(title = "删除字典类型", type = BusinessType.DELETE)
    public Result<Void> deleteType(@PathVariable Long id) {
        dictService.deleteType(id);
        return Result.success();
    }

    /** 指定类型的字典数据（不分页） */
    @Operation(summary = "字典数据列表")
    @GetMapping("/{dictType}/data")
    @PreAuthorize("hasAuthority('system:dict:list')")
    public Result<List<SysDictData>> listData(@PathVariable String dictType) {
        return Result.success(dictService.listData(dictType));
    }

    /** 新增字典数据 */
    @Operation(summary = "新增字典数据")
    @PostMapping("/data")
    @PreAuthorize("hasAuthority('system:dict:add')")
    @OperLog(title = "新增字典数据", type = BusinessType.INSERT)
    public Result<SysDictData> createData(@Valid @RequestBody DictDataSaveRequest request) {
        return Result.success(dictService.createData(request));
    }

    /** 编辑字典数据 */
    @Operation(summary = "编辑字典数据")
    @PutMapping("/data/{id}")
    @PreAuthorize("hasAuthority('system:dict:edit')")
    @OperLog(title = "编辑字典数据", type = BusinessType.UPDATE)
    public Result<SysDictData> updateData(@PathVariable Long id, @Valid @RequestBody DictDataSaveRequest request) {
        return Result.success(dictService.updateData(id, request));
    }

    /** 删除字典数据 */
    @Operation(summary = "删除字典数据")
    @DeleteMapping("/data/{id}")
    @PreAuthorize("hasAuthority('system:dict:remove')")
    @OperLog(title = "删除字典数据", type = BusinessType.DELETE)
    public Result<Void> deleteData(@PathVariable Long id) {
        dictService.deleteData(id);
        return Result.success();
    }

    /** 字典下拉选项：登录即可，仅返回启用数据 */
    @Operation(summary = "字典下拉选项")
    @GetMapping("/options/{dictType}")
    public Result<List<DictOptionVO>> options(@PathVariable String dictType) {
        return Result.success(dictService.options(dictType));
    }
}
