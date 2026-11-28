package com.lowcode.viz.module.share.controller;

import com.lowcode.viz.common.Result;
import com.lowcode.viz.module.dataset.dto.ComponentFilterRequest;
import com.lowcode.viz.module.dataset.service.DatasetPreviewService;
import com.lowcode.viz.module.dataset.vo.DatasetPreviewVO;
import com.lowcode.viz.module.share.dto.ViewDatasetPreviewRequest;
import com.lowcode.viz.module.share.dto.ViewPasswordRequest;
import com.lowcode.viz.module.share.service.ViewService;
import com.lowcode.viz.module.share.vo.ViewTicketVO;
import com.lowcode.viz.module.share.vo.ViewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 查看端公开接口：无需登录（SecurityConfig 已放行 /api/view/**）。
 * <p>PASSWORD 模式先调 verify 换取票据，再在 GET 请求中通过 X-View-Ticket 头携带。</p>
 */
@Tag(name = "查看端（公开）")
@RestController
@RequestMapping("/api/view")
@RequiredArgsConstructor
public class ViewController {

    private final ViewService viewService;

    private final DatasetPreviewService datasetPreviewService;

    /** 查看分享页渲染数据 */
    @Operation(summary = "查看分享页")
    @GetMapping("/{token}")
    public Result<ViewVO> view(@PathVariable String token,
                               @RequestHeader(value = "X-View-Ticket", required = false) String ticket) {
        return Result.success(viewService.get(token, ticket));
    }

    /** 校验访问密码并签发查看票据 */
    @Operation(summary = "校验分享密码")
    @PostMapping("/{token}/verify")
    public Result<ViewTicketVO> verify(@PathVariable String token,
                                       @Valid @RequestBody ViewPasswordRequest request) {
        return Result.success(viewService.verify(token, request.getPassword()));
    }

    /**
     * 匿名查看端的图表取数：组件条件由服务端从分享快照读取并强制应用，
     * 客户端传入的 componentFilters 一律忽略。
     */
    @Operation(summary = "查看端数据集取数")
    @PostMapping("/{token}/datasets/{datasetId}/preview")
    public Result<DatasetPreviewVO> datasetPreview(
            @PathVariable String token,
            @PathVariable Long datasetId,
            @RequestHeader(value = "X-View-Ticket", required = false) String ticket,
            @RequestBody(required = false) ViewDatasetPreviewRequest request) {
        List<ComponentFilterRequest> filters = viewService.componentFilters(
                token, ticket, datasetId, request == null ? null : request.getComponentUid());
        return Result.success(datasetPreviewService.previewDataset(
                datasetId, request == null ? null : request.getParams(), null, filters));
    }
}
