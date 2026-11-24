package com.lowcode.viz.datasource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.common.crypto.AesUtil;
import com.lowcode.viz.datasource.dialect.DataSourceDialect;
import com.lowcode.viz.datasource.dialect.DataSourceSpec;
import com.lowcode.viz.datasource.dialect.DialectRegistry;
import com.lowcode.viz.datasource.dialect.H2Dialect;
import com.lowcode.viz.datasource.dialect.MysqlDialect;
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

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 数据源服务：CRUD、连接测试、启停。
 * <p>密码使用 AES 加密后存 password_cipher；对外 VO 只暴露 hasPassword。</p>
 * <p>数据库类型差异（URL 拼装、参数校验、默认用户名/主机/端口）全部由
 * {@link DialectRegistry} 的方言实现处理，本类不再有类型分支。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DataSourceService {

    /** 当前支持的数据源类型（保留常量便于既有调用方引用） */
    public static final String TYPE_MYSQL = MysqlDialect.TYPE;

    public static final String TYPE_H2 = H2Dialect.TYPE;

    private static final long DEFAULT_PAGE_SIZE = 10L;

    private static final long MAX_PAGE_SIZE = 100L;

    private final DsDatasourceMapper datasourceMapper;

    private final AesUtil aesUtil;

    private final DataSourceConnectionTester connectionTester;

    private final DialectRegistry dialectRegistry;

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

    /** 新增数据源：密码加密存储，地址参数由方言校验与补默认值 */
    @Transactional(rollbackFor = Exception.class)
    public DataSourceVO create(DataSourceSaveRequest request) {
        DataSourceDialect dialect = dialectRegistry.require(request.getType());
        DataSourceSpec spec = specOf(request);
        dialect.validate(spec);

        DsDatasource entity = new DsDatasource();
        entity.setName(request.getName());
        applyDialect(dialect, spec, entity);
        entity.setPasswordCipher(StringUtils.hasText(request.getPassword())
                ? aesUtil.encrypt(request.getPassword()) : null);
        entity.setPoolMax(request.getPoolMax() == null ? 10 : request.getPoolMax());
        entity.setPoolTimeout(request.getPoolTimeout() == null ? 30 : request.getPoolTimeout());
        entity.setStatus(1);
        entity.setRemark(request.getRemark());
        datasourceMapper.insert(entity);
        log.info("新增数据源: id={}, name={}, type={}, host={}:{}", entity.getId(), entity.getName(),
                entity.getType(), entity.getHost(), entity.getPort());
        return toVO(requireDatasource(entity.getId()));
    }

    /** 编辑数据源：password 为空表示保留原密码 */
    @Transactional(rollbackFor = Exception.class)
    public DataSourceVO update(Long id, DataSourceSaveRequest request) {
        DsDatasource entity = requireDatasource(id);
        DataSourceDialect dialect = dialectRegistry.require(request.getType());
        DataSourceSpec spec = specOf(request);
        dialect.validate(spec);

        entity.setName(request.getName());
        applyDialect(dialect, spec, entity);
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
        log.info("编辑数据源: id={}, name={}, type={}", id, request.getName(), entity.getType());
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
        DataSourceDialect dialect = dialectRegistry.require(request.getType());
        DataSourceSpec spec = new DataSourceSpec(request.getHost(), request.getPort(),
                request.getDatabaseName(), request.getUsername(), request.getPassword());
        return connectionTester.test(dialect.type(), spec);
    }

    /** 已保存数据源的连接测试：回写最近测试时间与结果 */
    public DataSourceTestVO testById(Long id) {
        DsDatasource entity = requireDatasource(id);
        String password = aesUtil.decrypt(entity.getPasswordCipher());
        DataSourceSpec spec = new DataSourceSpec(entity.getHost(), entity.getPort(),
                entity.getDatabaseName(), entity.getUsername(), password);
        DataSourceTestVO result = connectionTester.test(entity.getType(), spec);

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

    /** 请求 DTO -> 连接参数值对象 */
    private DataSourceSpec specOf(DataSourceSaveRequest request) {
        return new DataSourceSpec(request.getHost(), request.getPort(),
                request.getDatabaseName(), request.getUsername(), request.getPassword());
    }

    /**
     * 按方言写入类型与地址信息：未填写的字段使用方言默认值（H2：localhost/0/sa）。
     */
    private void applyDialect(DataSourceDialect dialect, DataSourceSpec spec, DsDatasource entity) {
        entity.setType(dialect.type());
        entity.setHost(StringUtils.hasText(spec.host()) ? spec.host().trim() : dialect.defaultHost());
        entity.setPort(spec.port() != null ? spec.port() : dialect.defaultPort());
        entity.setDatabaseName(spec.databaseName());
        entity.setUsername(StringUtils.hasText(spec.username())
                ? spec.username().trim() : dialect.defaultUsername());
    }

    /**
     * 打开数据源连接，供数据集预览等场景使用；调用方负责关闭。
     * <p>连接失败统一转换为业务异常，错误信息不含密码。</p>
     */
    public Connection openConnection(Long datasourceId) {
        DsDatasource entity = requireDatasource(datasourceId);
        if (entity.getStatus() == null || entity.getStatus() != 1) {
            throw new BusinessException("数据源已停用，无法使用");
        }
        DataSourceDialect dialect = dialectRegistry.require(entity.getType());
        String password = StringUtils.hasText(entity.getPasswordCipher())
                ? aesUtil.decrypt(entity.getPasswordCipher()) : "";
        String username = StringUtils.hasText(entity.getUsername())
                ? entity.getUsername() : dialect.defaultUsername();
        DataSourceSpec spec = new DataSourceSpec(entity.getHost(), entity.getPort(),
                entity.getDatabaseName(), username, password);
        String url = dialect.buildUrl(spec);
        try {
            DriverManager.setLoginTimeout(DataSourceConnectionTester.LOGIN_TIMEOUT_SECONDS);
            return DriverManager.getConnection(url, username, password);
        } catch (SQLException e) {
            log.warn("打开数据源连接失败: id={}, url={}, error={}", datasourceId, url, e.getMessage());
            throw new BusinessException("数据源连接失败：" + connectionTester.friendlyMessage(e));
        }
    }

    /** 校验数据源存在（未逻辑删除） */
    public void assertExists(Long datasourceId) {
        requireDatasource(datasourceId);
    }

    /** 批量获取数据源名称：id → name，用于列表展示 */
    public Map<Long, String> nameMap(Collection<Long> datasourceIds) {
        if (datasourceIds == null || datasourceIds.isEmpty()) {
            return Map.of();
        }
        List<DsDatasource> list = datasourceMapper.selectBatchIds(datasourceIds);
        return list.stream().collect(Collectors.toMap(DsDatasource::getId, DsDatasource::getName, (a, b) -> a));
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
