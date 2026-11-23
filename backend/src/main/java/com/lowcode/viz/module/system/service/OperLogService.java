package com.lowcode.viz.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.util.TimeUtils;
import com.lowcode.viz.module.system.entity.SysOperLog;
import com.lowcode.viz.module.system.mapper.SysOperLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 操作日志服务：切面写入 + 分页查询 + 清空。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperLogService {

    private static final long MAX_PAGE_SIZE = 100L;

    /** 参数与响应最大长度 */
    public static final int MAX_CONTENT_LENGTH = 2000;

    private final SysOperLogMapper operLogMapper;

    /** 写入一条操作日志，失败只 warn，不影响业务 */
    public void record(SysOperLog operLog) {
        try {
            operLogMapper.insert(operLog);
        } catch (Exception e) {
            log.warn("写入操作日志失败: title={}, error={}", operLog.getTitle(), e.getMessage());
        }
    }

    /** 分页查询：title / operName 模糊，status 精确，时间范围闭区间 */
    public PageResult<SysOperLog> page(long pageNum, long pageSize, String title, String operName,
                                       Integer status, String beginTime, String endTime) {
        long current = pageNum <= 0 ? 1 : pageNum;
        long size = pageSize <= 0 ? 10 : Math.min(pageSize, MAX_PAGE_SIZE);
        LambdaQueryWrapper<SysOperLog> wrapper = new LambdaQueryWrapper<SysOperLog>()
                .like(StringUtils.hasText(title), SysOperLog::getTitle, title)
                .like(StringUtils.hasText(operName), SysOperLog::getOperName, operName)
                .eq(status != null, SysOperLog::getStatus, status)
                .ge(StringUtils.hasText(beginTime), SysOperLog::getOperTime, TimeUtils.parseOptional(beginTime))
                .le(StringUtils.hasText(endTime), SysOperLog::getOperTime, TimeUtils.parseEndOptional(endTime))
                .orderByDesc(SysOperLog::getId);
        Page<SysOperLog> page = operLogMapper.selectPage(new Page<>(current, size), wrapper);
        return PageResult.of(page, page.getRecords());
    }

    /** 清空操作日志（物理删除） */
    public void clear() {
        operLogMapper.delete(new LambdaQueryWrapper<>());
        log.info("操作日志已清空");
    }
}
