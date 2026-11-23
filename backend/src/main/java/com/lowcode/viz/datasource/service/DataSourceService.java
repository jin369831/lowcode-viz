package com.lowcode.viz.datasource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.crypto.AesUtil;
import com.lowcode.viz.datasource.dto.DataSourceSaveRequest;
import com.lowcode.viz.datasource.dto.DataSourceTestRequest;
import com.lowcode.viz.datasource.entity.DsDatasource;
import com.lowcode.viz.datasource.mapper.DsDatasourceMapper;
import com.lowcode.viz.datasource.vo.DataSourceVO;
import com.lowcode.viz.datasource.vo.DataSourceTestVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 数据源服务：CRUD、连接测试、启停。
 * <p>密码使用 AES 加密后存 password_cipher；对外 VO 只暴露 hasPassword。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DataSourceService {

    /** 当前支持的数据源类型 */
    public static final String TYPE_MYSQL = "MYSQL";

    private static final long DEFAULT_PAGE_SIZE = 10L;

    private static final long MAX_PAGE_SIZE = 100L;

    private final DsDatasourceMapper datasourceMapper;

    private final AesUtil aesUtil;

    private final DataSourceConnectionTester connectionTester;

    /** 分页查询：keyword 匹配名称/主机/库名，status 精确匹配 */
    public PageResult<DataSourceVO> page(long pageNum, long pageSize, String keyword, Integer status) {
        long current = Math.max(pageNum, 1L);
        long size = pageSize <= 0 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);

        LambdaQueryWrapper<DsDatasource> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            wrapper.and(w -> w.like(DsDatasource::getName, trimmed)
                    .or()
                    .like(DsDatasource::getHost, trimmed)
                    .or()
                    .like(DsDatasource::getDatabaseName, trimmed));
        }
        if (status != null) {
            wrapper.eq(DsDatasource::getStatus, status);
        }
        wrapper.orderByDesc(DsDatasource::getId);

        Page<DsDatasource> page = datasourceMapper.selectPage(new Page<>(current, size), wrapper);
        List<DataSourceVO> records = page.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(page, records);
    }

    /** 详情 */
    public DataSourceVO get(Long id) {
        return toVO(requireDatasource(id));
    }

    /** 新增数据源：密码加密存储 */
    @Transactional(rollbackFor = Exception.class)
    public DataSourceVO create(DataSourceSaveRequest request) {
        String type = normalizeType(request.getType());
        DsDatasource entity = new DsDatasource();
        entity.setName(request.getName());
        entity.setType(type);
        entity.setHost(request.getHost());
        entity.setPort(request.getPort());
        entity.setDatabaseName(request.getDatabaseName());
        entity.setUsername(request.getUsername());
        entity.setPasswordCipher(StringUtils.hasText(request.getPassword())
                ? aesUtil.encrypt(request.getPassword()) : null);
        entity.setPoolMax(request.getPoolMax() == null ? 10 : request.getPoolMax());
        entity.setPoolTimeout(request.getPoolTimeout() == null ? 30 : request.getPoolTimeout());
        entity.setStatus(1);
        entity.setRemark(request.getRemark());
        datasourceMapper.insert(entity);
        log.info("新增数据源: id={}, name={}, host={}:{}", entity.getId(), entity.getName(),
                entity.getHost(), entity.getPort());
        return toVO(requireDatasource(entity.getId()));
    }

    /** 编辑数据源：password 为空表示保留原密码 */
    @Transactional(rollbackFor = Exception.class)
    public DataSourceVO update(Long id, DataSourceSaveRequest request) {
        DsDatasource entity = requireDatasource(id);
        entity.setName(request.getName());
        entity.setType(normalizeType(request.getType()));
        entity.setHost(request.getHost());
        entity.setPort(request.getPort());
        entity.setDatabaseName(request.getDatabaseName());
        entity.setUsername(request.getUsername());
        if (StringUtils.hasText(request.getPassword())) {
            entity.setPasswordCipher(aesUtil.encrypt(request.getPassword()));
        }
        if (request.getPoolMax() != null) {
            entity.setPoolMax(request.getPoolMax());
        }
        if (request.getPoolTimeout() != null) {
            entity.setPoolTimeout(request.getPoolTimeout());
        }
        if (request.getRemark() != null) {
            entity.setRemark(request.getRemark());
        }
        datasourceMapper.updateById(entity);
        log.info("编辑数据源: id={}, name={}", id, request.getName());
        return toVO(requireDatasource(id));
    }

    /** 删除数据源（逻辑删除） */
    public void delete(Long id) {
        requireDatasource(id);
        datasourceMapper.deleteById(id);
        log.info("删除数据源: id={}", id);
    }

    /** 临时连接测试：不落库 */
    public DataSourceTestVO testTemporary(DataSourceTestRequest request) {
        requireMysqlType(request.getType());
        return connectionTester.testMysql(request.getHost(), request.getPort(),
                request.getDatabaseName(), request.getUsername(), request.getPassword());
    }

    /** 已保存数据源的连接测试：回写最近测试时间与结果 */
    public DataSourceTestVO testById(Long id) {
        DsDatasource entity = requireDatasource(id);
        requireMysqlType(entity.getType());
        String password = aesUtil.decrypt(entity.getPasswordCipher());
        DataSourceTestVO result = connectionTester.testMysql(entity.getHost(), entity.getPort(),
                entity.getDatabaseName(), entity.getUsername(), password);

        DsDatasource update = new DsDatasource();
        update.setId(entity.getId());
        update.setLastCheckTime(LocalDateTime.now());
        update.setLastCheckOk(Boolean.TRUE.equals(result.getSuccess()) ? 1 : 0);
        datasourceMapper.updateById(update);
        log.info("数据源连接测试: id={}, success={}", id, result.getSuccess());
        return result;
    }

    /** 启停数据源 */
    public void updateStatus(Long id, Integer status) {
        requireDatasource(id);
        DsDatasource update = new DsDatasource();
        update.setId(id);
        update.setStatus(status);
        datasourceMapper.updateById(update);
    }

    private DsDatasource requireDatasource(Long id) {
        DsDatasource entity = datasourceMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("数据源不存在");
        }
        return entity;
    }

    /** 类型归一化：缺省按 MYSQL，非 MYSQL 直接拒绝 */
    private String normalizeType(String type) {
        String normalized = StringUtils.hasText(type) ? type.trim().toUpperCase() : TYPE_MYSQL;
        requireMysqlType(normalized);
        return normalized;
    }

    private void requireMysqlType(String type) {
        String normalized = StringUtils.hasText(type) ? type.trim().toUpperCase() : TYPE_MYSQL;
        if (!TYPE_MYSQL.equals(normalized)) {
            throw new BusinessException("暂不支持的数据源类型：" + type);
        }
    }

    private DataSourceVO toVO(DsDatasource entity) {
        DataSourceVO vo = new DataSourceVO();
        vo.setId(entity.getId());
        vo.setName(entity.getName());
        vo.setType(entity.getType());
        vo.setHost(entity.getHost());
        vo.setPort(entity.getPort());
        vo.setDatabaseName(entity.getDatabaseName());
        vo.setUsername(entity.getUsername());
        vo.setPoolMax(entity.getPoolMax());
        vo.setPoolTimeout(entity.getPoolTimeout());
        vo.setStatus(entity.getStatus());
        vo.setRemark(entity.getRemark());
        vo.setHasPassword(StringUtils.hasText(entity.getPasswordCipher()));
        vo.setLastCheckTime(entity.getLastCheckTime());
        vo.setLastCheckOk(entity.getLastCheckOk() == null ? null : entity.getLastCheckOk() == 1);
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }
}
