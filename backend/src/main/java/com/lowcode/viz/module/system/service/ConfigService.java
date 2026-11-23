package com.lowcode.viz.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.module.system.dto.ConfigSaveRequest;
import com.lowcode.viz.module.system.entity.SysConfig;
import com.lowcode.viz.module.system.mapper.SysConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 参数配置服务：config_key 全局唯一。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigService {

    private static final long MAX_PAGE_SIZE = 100L;

    private final SysConfigMapper configMapper;

    /** 分页查询：configName / configKey 模糊 */
    public PageResult<SysConfig> page(long pageNum, long pageSize, String configName, String configKey) {
        long current = pageNum <= 0 ? 1 : pageNum;
        long size = pageSize <= 0 ? 10 : Math.min(pageSize, MAX_PAGE_SIZE);
        LambdaQueryWrapper<SysConfig> wrapper = new LambdaQueryWrapper<SysConfig>()
                .like(StringUtils.hasText(configName), SysConfig::getConfigName, configName)
                .like(StringUtils.hasText(configKey), SysConfig::getConfigKey, configKey)
                .orderByDesc(SysConfig::getId);
        Page<SysConfig> page = configMapper.selectPage(new Page<>(current, size), wrapper);
        return PageResult.of(page, page.getRecords());
    }

    /** 新增参数：键名唯一 */
    public SysConfig create(ConfigSaveRequest request) {
        assertKeyAvailable(request.getConfigKey(), null);
        SysConfig entity = new SysConfig();
        entity.setConfigName(request.getConfigName());
        entity.setConfigKey(request.getConfigKey());
        entity.setConfigValue(request.getConfigValue());
        entity.setConfigType(StringUtils.hasText(request.getConfigType()) ? request.getConfigType() : "SYSTEM");
        entity.setRemark(request.getRemark());
        configMapper.insert(entity);
        log.info("新增参数配置: key={}", entity.getConfigKey());
        return requireConfig(entity.getId());
    }

    /** 修改参数：键名唯一（排除自身） */
    public SysConfig update(Long id, ConfigSaveRequest request) {
        SysConfig entity = requireConfig(id);
        assertKeyAvailable(request.getConfigKey(), id);
        entity.setConfigName(request.getConfigName());
        entity.setConfigKey(request.getConfigKey());
        entity.setConfigValue(request.getConfigValue());
        if (StringUtils.hasText(request.getConfigType())) {
            entity.setConfigType(request.getConfigType());
        }
        entity.setRemark(request.getRemark());
        configMapper.updateById(entity);
        return requireConfig(id);
    }

    /** 删除参数 */
    public void delete(Long id) {
        requireConfig(id);
        configMapper.deleteById(id);
    }

    /** 校验键名未被占用 */
    private void assertKeyAvailable(String configKey, Long excludeId) {
        Long count = configMapper.selectCount(new LambdaQueryWrapper<SysConfig>()
                .eq(SysConfig::getConfigKey, configKey)
                .ne(excludeId != null, SysConfig::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException("参数键名已存在");
        }
    }

    private SysConfig requireConfig(Long id) {
        SysConfig entity = configMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("参数配置不存在");
        }
        return entity;
    }
}
