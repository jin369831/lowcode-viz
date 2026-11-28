package com.lowcode.viz.module.template.controller;

import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.enums.BusinessType;
import com.lowcode.viz.module.template.dto.TemplateFromPageRequest;
import com.lowcode.viz.module.template.dto.TemplateInstantiateRequest;
import com.lowcode.viz.module.template.dto.TemplateSaveRequest;
import com.lowcode.viz.module.template.dto.TemplateUpdateRequest;
import com.lowcode.viz.module.template.service.TemplateService;
import com.lowcode.viz.module.template.vo.TemplateDetailVO;
import com.lowcode.viz.module.template.vo.TemplateFavoriteVO;
import com.lowcode.viz.module.template.vo.TemplateInstantiateVO;
import com.lowcode.viz.module.template.vo.TemplateVO;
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
 * 模板市场接口：浏览、收藏、从页面沉淀、实例化。
 */
@Tag(name = "模板市场")
@RestController
@RequestMapping("/api/templates")
@RequiredArgsConstructor
public class TemplateController {

    private final TemplateService templateService;

    @Operation(summary = "模板分页")
    @GetMapping
    @PreAuthorize("hasAuthority('template:list')")
    public Result<PageResult<TemplateVO>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Boolean onlyMine,
            @RequestParam(required = false) Boolean favorite,
            @RequestParam(required = false) Integer status) {
        long pn = page != null ? page : pageNum;
        long ps = size != null ? size : pageSize;
        return Result.success(templateService.page(pn, ps, keyword, categoryId, type, onlyMine, favorite, status));
    }

    @Operation(summary = "模板详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('template:list')")
    public Result<TemplateDetailVO> detail(@PathVariable Long id) {
        return Result.success(templateService.detail(id));
    }

    @Operation(summary = "新建模板")
    @PostMapping
    @PreAuthorize("hasAuthority('template:add')")
    @OperLog(title = "新建模板", type = BusinessType.INSERT)
    public Result<TemplateDetailVO> create(@Valid @RequestBody TemplateSaveRequest request) {
        return Result.success(templateService.create(request));
    }

    @Operation(summary = "从页面创建模板")
    @PostMapping("/from-page/{pageId}")
    @PreAuthorize("hasAuthority('template:add')")
    @OperLog(title = "从页面创建模板", type = BusinessType.INSERT)
    public Result<TemplateDetailVO> fromPage(@PathVariable Long pageId,
                                             @Valid @RequestBody TemplateFromPageRequest request) {
        return Result.success(templateService.fromPage(pageId, request));
    }

    @Operation(summary = "修改模板元信息")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('template:edit')")
    @OperLog(title = "修改模板", type = BusinessType.UPDATE)
    public Result<TemplateDetailVO> update(@PathVariable Long id,
                                          @Valid @RequestBody TemplateUpdateRequest request) {
        return Result.success(templateService.update(id, request));
    }

    @Operation(summary = "删除模板")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('template:remove')")
    @OperLog(title = "删除模板", type = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable Long id) {
        templateService.delete(id);
        return Result.success();
    }

    @Operation(summary = "收藏模板")
    @PostMapping("/{id}/favorite")
    @OperLog(title = "收藏模板", type = BusinessType.OTHER)
    public Result<TemplateFavoriteVO> favorite(@PathVariable Long id) {
        return Result.success(templateService.favorite(id));
    }

    @Operation(summary = "取消收藏模板")
    @DeleteMapping("/{id}/favorite")
    @OperLog(title = "取消收藏模板", type = BusinessType.OTHER)
    public Result<TemplateFavoriteVO> unfavorite(@PathVariable Long id) {
        return Result.success(templateService.unfavorite(id));
    }

    @Operation(summary = "实例化模板为页面")
    @PostMapping("/{id}/instantiate")
    @PreAuthorize("hasAuthority('page:add')")
    @OperLog(title = "实例化模板", type = BusinessType.INSERT)
    public Result<TemplateInstantiateVO> instantiate(@PathVariable Long id,
                                                     @RequestBody(required = false) TemplateInstantiateRequest request) {
        String name = request == null ? null : request.getName();
        return Result.success(templateService.instantiate(id, name));
    }
}
