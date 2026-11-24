package com.lowcode.viz.module.page.controller;

import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.dto.StatusRequest;
import com.lowcode.viz.common.enums.BusinessType;
import com.lowcode.viz.module.page.dto.PageComponentsRequest;
import com.lowcode.viz.module.page.dto.PagePublishRequest;
import com.lowcode.viz.module.page.dto.PageSaveRequest;
import com.lowcode.viz.module.page.service.PageService;
import com.lowcode.viz.module.page.service.PageVersionService;
import com.lowcode.viz.module.page.vo.PageDetailVO;
import com.lowcode.viz.module.page.vo.PageOptionVO;
import com.lowcode.viz.module.page.vo.PageVersionDetailVO;
import com.lowcode.viz.module.page.vo.PageVersionVO;
import com.lowcode.viz.module.page.vo.PageVO;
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
 * 可视化页面管理接口（权限码 page:*）。
 */
@Tag(name = "可视化页面")
@RestController
@RequestMapping("/api/pages")
@RequiredArgsConstructor
public class PageController {

    private final PageService pageService;

    private final PageVersionService pageVersionService;

    /** 分页查询页面 */
    @Operation(summary = "页面分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('page:list')")
    public Result<PageResult<PageVO>> page(@RequestParam(defaultValue = "1") long pageNum,
                                           @RequestParam(defaultValue = "10") long pageSize,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) Integer status) {
        return Result.success(pageService.page(pageNum, pageSize, keyword, status));
    }

    /** 页面详情（含组件列表） */
    @Operation(summary = "页面详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('page:list')")
    public Result<PageDetailVO> get(@PathVariable Long id) {
        return Result.success(pageService.get(id));
    }

    /** 新建页面（可带组件） */
    @Operation(summary = "新建页面")
    @PostMapping
    @PreAuthorize("hasAuthority('page:add')")
    @OperLog(title = "新建页面", type = BusinessType.INSERT)
    public Result<PageDetailVO> create(@Valid @RequestBody PageSaveRequest request) {
        return Result.success(pageService.create(request));
    }

    /** 整体保存页面：基础信息 + 全部组件（替换式） */
    @Operation(summary = "保存页面")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('page:edit')")
    @OperLog(title = "保存页面", type = BusinessType.UPDATE)
    public Result<PageDetailVO> update(@PathVariable Long id,
                                       @Valid @RequestBody PageSaveRequest request) {
        return Result.success(pageService.update(id, request));
    }

    /** 仅保存组件列表：先删后插，整体替换 */
    @Operation(summary = "整页保存组件")
    @PutMapping("/{id}/components")
    @PreAuthorize("hasAuthority('page:edit')")
    @OperLog(title = "保存页面组件", type = BusinessType.UPDATE)
    public Result<PageDetailVO> saveComponents(@PathVariable Long id,
                                               @Valid @RequestBody PageComponentsRequest request) {
        return Result.success(pageService.saveComponents(id, request.getComponents(), request.getVersion()));
    }

    /** 删除页面：组件一并逻辑删除 */
    @Operation(summary = "删除页面")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('page:remove')")
    @OperLog(title = "删除页面", type = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable Long id) {
        pageService.delete(id);
        return Result.success();
    }

    /** 启用/停用页面 */
    @Operation(summary = "启用/停用页面")
    @PutMapping("/{id}/status")
    @PreAuthorize("hasAuthority('page:edit')")
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        pageService.updateStatus(id, request.getStatus());
        return Result.success();
    }

    /** 发布页面：生成整页快照并写入新版本（无组件时允许发布，message 提示） */
    @Operation(summary = "发布页面")
    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAuthority('page:publish')")
    @OperLog(title = "发布页面", type = BusinessType.INSERT)
    public Result<PageVersionVO> publish(@PathVariable Long id,
                                         @Valid @RequestBody(required = false) PagePublishRequest request) {
        PageVersionVO version = pageVersionService.publish(id, request == null ? null : request.getRemark());
        Result<PageVersionVO> result = Result.success(version);
        if (pageService.componentCount(id) == 0) {
            result.setMessage("页面暂无组件");
        }
        return result;
    }

    /** 发布版本列表（倒序） */
    @Operation(summary = "页面发布版本列表")
    @GetMapping("/{id}/versions")
    @PreAuthorize("hasAuthority('page:list')")
    public Result<List<PageVersionVO>> versions(@PathVariable Long id) {
        return Result.success(pageVersionService.list(id));
    }

    /** 发布版本详情（含解析后的快照 JSON） */
    @Operation(summary = "页面发布版本详情")
    @GetMapping("/{id}/versions/{versionId}")
    @PreAuthorize("hasAuthority('page:list')")
    public Result<PageVersionDetailVO> versionDetail(@PathVariable Long id,
                                                     @PathVariable Long versionId) {
        return Result.success(pageVersionService.detail(id, versionId));
    }

    /** 按发布版本恢复页面 */
    @Operation(summary = "恢复页面版本")
    @PostMapping("/{id}/versions/{versionId}/restore")
    @PreAuthorize("hasAuthority('page:edit')")
    @OperLog(title = "恢复页面版本", type = BusinessType.UPDATE)
    public Result<PageDetailVO> restore(@PathVariable Long id, @PathVariable Long versionId) {
        return Result.success(pageVersionService.restore(id, versionId));
    }

    /** 页面下拉选项（登录即可） */
    @Operation(summary = "页面选项")
    @GetMapping("/options")
    public Result<List<PageOptionVO>> options() {
        return Result.success(pageService.options());
    }
}
