package com.lowcode.viz.datasource.controller;

import com.lowcode.viz.common.Result;
import com.lowcode.viz.datasource.dto.DataSourceTestRequest;
import com.lowcode.viz.datasource.service.DataSourceTestService;
import com.lowcode.viz.datasource.vo.DataSourceTestVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据源接口（需要登录）。
 */
@RestController
@RequestMapping("/api/datasource")
@RequiredArgsConstructor
public class DataSourceTestController {

    private final DataSourceTestService dataSourceTestService;

    /** 测试数据源连通性 */
    @PostMapping("/test")
    public Result<DataSourceTestVO> test(@Valid @RequestBody DataSourceTestRequest request) {
        return Result.success(dataSourceTestService.testConnection(request));
    }
}
