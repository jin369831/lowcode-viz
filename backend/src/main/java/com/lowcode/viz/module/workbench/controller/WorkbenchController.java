package com.lowcode.viz.module.workbench.controller;

import com.lowcode.viz.common.Result;
import com.lowcode.viz.module.workbench.service.WorkbenchService;
import com.lowcode.viz.module.workbench.vo.WorkbenchSummaryVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 工作台概览接口：登录即可访问，无额外权限码。
 */
@Tag(name = "工作台")
@RestController
@RequestMapping("/api/workbench")
@RequiredArgsConstructor
public class WorkbenchController {

    private final WorkbenchService workbenchService;

    @Operation(summary = "工作台概览")
    @GetMapping("/summary")
    public Result<WorkbenchSummaryVO> summary() {
        return Result.success(workbenchService.summary());
    }
}
