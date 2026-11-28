package com.lowcode.viz.module.template.controller;

import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.enums.BusinessType;
import com.lowcode.viz.module.template.dto.TemplateCategorySaveRequest;
import com.lowcode.viz.module.template.service.TemplateCategoryService;
import com.lowcode.viz.module.template.vo.TemplateCategoryVO;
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
 * 模板分类接口：查询对登录用户开放，维护仅 ADMIN。
 */
@Tag(name = "模板分类")
@RestController
@RequestMapping("/api/templates/categories")
@RequiredArgsConstructor
public class TemplateCategoryController {

    private final TemplateCategoryService categoryService;

    @Operation(summary = "分类列表")
    @GetMapping
    public Result<List<TemplateCategoryVO>> list(
            @RequestParam(defaultValue = "false") boolean onlyEnabled) {
        return Result.success(categoryService.list(onlyEnabled));
    }

    @Operation(summary = "新增分类")
    @PostMapping
    @PreAuthorize("hasAuthority('template:category:manage')")
    @OperLog(title = "新增模板分类", type = BusinessType.INSERT)
    public Result<TemplateCategoryVO> create(@Valid @RequestBody TemplateCategorySaveRequest request) {
        return Result.success(categoryService.create(request));
    }

    @Operation(summary = "修改分类")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('template:category:manage')")
    @OperLog(title = "修改模板分类", type = BusinessType.UPDATE)
    public Result<TemplateCategoryVO> update(@PathVariable Long id,
                                             @Valid @RequestBody TemplateCategorySaveRequest request) {
        return Result.success(categoryService.update(id, request));
    }

    @Operation(summary = "删除分类")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('template:category:manage')")
    @OperLog(title = "删除模板分类", type = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable Long id) {
        categoryService.delete(id);
        return Result.success();
    }
}
