package com.lowcode.viz.datasource.controller;

import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.dto.StatusRequest;
import com.lowcode.viz.common.enums.BusinessType;
import com.lowcode.viz.datasource.dto.DataSourceSaveRequest;
import com.lowcode.viz.datasource.dto.DataSourceTestRequest;
import com.lowcode.viz.datasource.service.DataSourceService;
import com.lowcode.viz.datasource.vo.DataSourceVO;
import com.lowcode.viz.datasource.vo.DataSourceTestVO;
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
 * 数据源管理接口（权限码 datasource:*）。
 */
@Tag(name = "数据源管理")
@RestController
@RequestMapping("/api/datasources")
@RequiredArgsConstructor
public class DataSourceController {

    private final DataSourceService dataSourceService;

    /** 分页查询数据源 */
    @Operation(summary = "数据源分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('datasource:list')")
    public Result<PageResult<DataSourceVO>> page(@RequestParam(defaultValue = "1") long pageNum,
                                                 @RequestParam(defaultValue = "10") long pageSize,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) Integer status) {
        return Result.success(dataSourceService.page(pageNum, pageSize, keyword, status));
    }

    /** 数据源详情 */
    @Operation(summary = "数据源详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('datasource:list')")
    public Result<DataSourceVO> get(@PathVariable Long id) {
        return Result.success(dataSourceService.get(id));
    }

    /** 新增数据源 */
    @Operation(summary = "新增数据源")
    @PostMapping
    @PreAuthorize("hasAuthority('datasource:add')")
    @OperLog(title = "新增数据源", type = BusinessType.INSERT)
    public Result<DataSourceVO> create(@Valid @RequestBody DataSourceSaveRequest request) {
        return Result.success(dataSourceService.create(request));
    }

    /** 编辑数据源（password 为空表示不修改） */
    @Operation(summary = "编辑数据源")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('datasource:edit')")
    @OperLog(title = "编辑数据源", type = BusinessType.UPDATE)
    public Result<DataSourceVO> update(@PathVariable Long id,
                                       @Valid @RequestBody DataSourceSaveRequest request) {
        return Result.success(dataSourceService.update(id, request));
    }

    /** 删除数据源 */
    @Operation(summary = "删除数据源")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('datasource:remove')")
    @OperLog(title = "删除数据源", type = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable Long id) {
        dataSourceService.delete(id);
        return Result.success();
    }

    /** 临时连接测试（不落库） */
    @Operation(summary = "临时测试连接")
    @PostMapping("/test")
    @PreAuthorize("hasAuthority('datasource:test')")
    @OperLog(title = "测试数据源连接", type = BusinessType.OTHER)
    public Result<DataSourceTestVO> test(@Valid @RequestBody DataSourceTestRequest request) {
        return Result.success(dataSourceService.testTemporary(request));
    }

    /** 已保存数据源的连接测试（回写最近测试结果） */
    @Operation(summary = "测试已保存数据源")
    @PostMapping("/{id}/test")
    @PreAuthorize("hasAuthority('datasource:test')")
    @OperLog(title = "测试数据源连接", type = BusinessType.OTHER)
    public Result<DataSourceTestVO> testById(@PathVariable Long id) {
        return Result.success(dataSourceService.testById(id));
    }

    /** 启停数据源 */
    @Operation(summary = "启用/停用数据源")
    @PutMapping("/{id}/status")
    @PreAuthorize("hasAuthority('datasource:edit')")
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        dataSourceService.updateStatus(id, request.getStatus());
        return Result.success();
    }
}
