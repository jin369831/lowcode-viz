package com.lowcode.viz.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.util.TimeUtils;
import com.lowcode.viz.common.web.RequestUtils;
import com.lowcode.viz.module.system.entity.SysLoginLog;
import com.lowcode.viz.module.system.mapper.SysLoginLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * 登录日志服务：登录成功/失败写库；写日志失败只 warn，不影响登录结果。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginLogService {

    private static final String SUCCESS_MESSAGE = "登录成功";

    private static final long MAX_PAGE_SIZE = 100L;

    private final SysLoginLogMapper loginLogMapper;

    /** 登录成功日志 */
    public void recordSuccess(String username) {
        record(username, 0, SUCCESS_MESSAGE);
    }

    /** 登录失败日志：message 为业务提示，不记录密码 */
    public void recordFailure(String username, String message) {
        record(username, 1, StringUtils.hasText(message) ? message : "登录失败");
    }

    /** 分页查询：username 模糊、status 精确、时间范围闭区间 */
    public PageResult<SysLoginLog> page(long pageNum, long pageSize, String username, Integer status,
                                       String beginTime, String endTime) {
        long current = pageNum <= 0 ? 1 : pageNum;
        long size = pageSize <= 0 ? 10 : Math.min(pageSize, MAX_PAGE_SIZE);
        LambdaQueryWrapper<SysLoginLog> wrapper = new LambdaQueryWrapper<SysLoginLog>()
                .like(StringUtils.hasText(username), SysLoginLog::getUsername, username)
                .eq(status != null, SysLoginLog::getStatus, status)
                .ge(StringUtils.hasText(beginTime), SysLoginLog::getLoginTime, TimeUtils.parseOptional(beginTime))
                .le(StringUtils.hasText(endTime), SysLoginLog::getLoginTime, TimeUtils.parseEndOptional(endTime))
                .orderByDesc(SysLoginLog::getId);
        Page<SysLoginLog> page = loginLogMapper.selectPage(new Page<>(current, size), wrapper);
        return PageResult.of(page, page.getRecords());
    }

    /** 清空登录日志（物理删除，日志不保留历史） */
    public void clear() {
        loginLogMapper.delete(new LambdaQueryWrapper<>());
        log.info("登录日志已清空");
    }

    private void record(String username, int status, String message) {
        try {
            HttpServletRequest request = RequestUtils.currentRequest().orElse(null);
            SysLoginLog logRecord = new SysLoginLog();
            logRecord.setUsername(RequestUtils.truncate(username, 64));
            logRecord.setIp(RequestUtils.clientIp(request));
            logRecord.setUserAgent(RequestUtils.userAgent(request));
            logRecord.setStatus(status);
            logRecord.setMessage(RequestUtils.truncate(message, 255));
            logRecord.setLoginTime(LocalDateTime.now());
            loginLogMapper.insert(logRecord);
        } catch (Exception e) {
            // 写日志失败不影响登录结果
            log.warn("写入登录日志失败: username={}, status={}, error={}", username, status, e.getMessage());
        }
    }
}
