package com.lowcode.viz.module.dataset.controller;

import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.annotation.OperLog;
import com.lowcode.viz.common.dto.StatusRequest;
import com.lowcode.viz.common.enums.BusinessType;
import com.lowcode.viz.module.dataset.dto.ComponentFilterRequest;
import com.lowcode.viz.module.dataset.dto.DatasetPreviewParamsRequest;
import com.lowcode.viz.module.dataset.dto.DatasetPreviewRequest;
import com.lowcode.viz.module.dataset.dto.DatasetSaveRequest;
import com.lowcode.viz.module.dataset.dto.FilterRuleRequest;
import com.lowcode.viz.module.dataset.dto.FilterRulesRequest;
import com.lowcode.viz.module.dataset.filter.DatasetFilterEvaluator;
import com.lowcode.viz.module.dataset.service.DatasetPreviewService;
import com.lowcode.viz.module.dataset.service.DatasetService;
import com.lowcode.viz.module.dataset.vo.DatasetOptionVO;
import com.lowcode.viz.module.dataset.vo.DatasetPreviewVO;
import com.lowcode.viz.module.dataset.vo.DatasetVO;
import com.lowcode.viz.module.dataset.vo.ValidateFiltersVO;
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
import java.util.Map;

/**
 * 数据集管理接口（权限码 dataset:*）。
 */
@Tag(name = "数据集管理")
@RestController
@RequestMapping("/api/datasets")
@RequiredArgsConstructor
public class DatasetController {

    private final DatasetService datasetService;

    private final DatasetPreviewService datasetPreviewService;

    private final DatasetFilterEvaluator filterEvaluator;

    /** 分页查询数据集 */
    @Operation(summary = "数据集分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('dataset:list')")
    public Result<PageResult<DatasetVO>> page(@RequestParam(defaultValue = "1") long pageNum,
                                              @RequestParam(defaultValue = "10") long pageSize,
                                              @RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) Long datasourceId,
                                              @RequestParam(required = false) Integer status) {
        return Result.success(datasetService.page(pageNum, pageSize, keyword, datasourceId, status));
    }

    /** 数据集详情 */
    @Operation(summary = "数据集详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('dataset:list')")
    public Result<DatasetVO> get(@PathVariable Long id) {
        return Result.success(datasetService.get(id));
    }

    /** 新增数据集 */
    @Operation(summary = "新增数据集")
    @PostMapping
    @PreAuthorize("hasAuthority('dataset:add')")
    @OperLog(title = "新增数据集", type = BusinessType.INSERT)
    public Result<DatasetVO> create(@Valid @RequestBody DatasetSaveRequest request) {
        return Result.success(datasetService.create(request));
    }

    /** 编辑数据集：整体覆盖字段与参数 */
    @Operation(summary = "编辑数据集")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('dataset:edit')")
    @OperLog(title = "编辑数据集", type = BusinessType.UPDATE)
    public Result<DatasetVO> update(@PathVariable Long id,
                                    @Valid @RequestBody DatasetSaveRequest request) {
        return Result.success(datasetService.update(id, request));
    }

    /** 删除数据集 */
    @Operation(summary = "删除数据集")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('dataset:remove')")
    @OperLog(title = "删除数据集", type = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable Long id) {
        datasetService.delete(id);
        return Result.success();
    }

    /** 启停数据集 */
    @Operation(summary = "启用/停用数据集")
    @PutMapping("/{id}/status")
    @PreAuthorize("hasAuthority('dataset:edit')")
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        datasetService.updateStatus(id, request.getStatus());
        return Result.success();
    }

    /** 即时预览：未保存的 SQL */
    @Operation(summary = "即时预览数据集")
    @PostMapping("/preview")
    @PreAuthorize("hasAuthority('dataset:add')")
    @OperLog(title = "预览数据集", type = BusinessType.OTHER)
    public Result<DatasetPreviewVO> preview(@Valid @RequestBody DatasetPreviewRequest request) {
        return Result.success(datasetPreviewService.previewTemporary(request));
    }

    /** 已保存数据集的预览：按参数默认值或传入参数执行 */
    @Operation(summary = "预览已保存数据集")
    @PostMapping("/{id}/preview")
    @PreAuthorize("hasAuthority('dataset:list')")
    @OperLog(title = "预览数据集", type = BusinessType.OTHER)
    public Result<DatasetPreviewVO> previewById(@PathVariable Long id,
                                                @RequestBody(required = false) DatasetPreviewParamsRequest request) {
        Map<String, String> params = request == null ? null : request.getParams();
        List<FilterRuleRequest> filterRules = request == null ? null : request.getFilterRules();
        List<ComponentFilterRequest> componentFilters = request == null ? null : request.getComponentFilters();
        return Result.success(datasetPreviewService.previewDataset(id, params, filterRules, componentFilters));
    }

    /** 数据集下拉选项（登录即可） */
    @Operation(summary = "数据集选项")
    @GetMapping("/options")
    public Result<List<DatasetOptionVO>> options() {
        return Result.success(datasetService.options());
    }

    /** 校验数据过滤规则表达式（不落库） */
    @Operation(summary = "校验数据过滤规则")
    @PostMapping("/validate-filters")
    @PreAuthorize("hasAuthority('dataset:add')")
    public Result<ValidateFiltersVO> validateFilters(@Valid @RequestBody FilterRulesRequest request) {
        filterEvaluator.validateRules(request.getFilterRules());
        return Result.success(new ValidateFiltersVO(true));
    }
}
