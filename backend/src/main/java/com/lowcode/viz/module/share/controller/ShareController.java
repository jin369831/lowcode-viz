package com.lowcode.viz.module.share.controller;

import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.enums.BusinessType;
import com.lowcode.viz.module.share.dto.ShareSaveRequest;
import com.lowcode.viz.module.share.dto.ShareUpdateRequest;
import com.lowcode.viz.module.share.service.ShareService;
import com.lowcode.viz.module.share.vo.ShareVO;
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
 * 页面分享链接管理接口（权限码 share:*）。
 */
@Tag(name = "页面分享链接")
@RestController
@RequestMapping("/api/shares")
@RequiredArgsConstructor
public class ShareController {

    private final ShareService shareService;

    /** 分页查询分享链接 */
    @Operation(summary = "分享链接分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('share:list')")
    public Result<PageResult<ShareVO>> page(@RequestParam(defaultValue = "1") long pageNum,
                                            @RequestParam(defaultValue = "10") long pageSize,
                                            @RequestParam(required = false) Long pageId) {
        return Result.success(shareService.page(pageNum, pageSize, pageId));
    }

    /** 新建分享链接（默认使用最新发布版本） */
    @Operation(summary = "新建分享链接")
    @PostMapping
    @PreAuthorize("hasAuthority('share:add')")
    @OperLog(title = "新建分享链接", type = BusinessType.INSERT)
    public Result<ShareVO> create(@Valid @RequestBody ShareSaveRequest request) {
        return Result.success(shareService.create(request));
    }

    /** 修改分享链接 */
    @Operation(summary = "修改分享链接")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('share:edit')")
    @OperLog(title = "修改分享链接", type = BusinessType.UPDATE)
    public Result<ShareVO> update(@PathVariable Long id, @Valid @RequestBody ShareUpdateRequest request) {
        return Result.success(shareService.update(id, request));
    }

    /** 逻辑删除分享链接 */
    @Operation(summary = "删除分享链接")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('share:remove')")
    @OperLog(title = "删除分享链接", type = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable Long id) {
        shareService.delete(id);
        return Result.success();
    }
}
