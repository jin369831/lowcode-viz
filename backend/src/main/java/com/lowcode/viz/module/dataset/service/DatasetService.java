package com.lowcode.viz.module.dataset.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.datasource.service.DataSourceService;
import com.lowcode.viz.module.dataset.dto.DatasetFieldRequest;
import com.lowcode.viz.module.dataset.dto.DatasetParamRequest;
import com.lowcode.viz.module.dataset.dto.DatasetSaveRequest;
import com.lowcode.viz.module.dataset.entity.DsDataset;
import com.lowcode.viz.module.dataset.entity.DsDatasetField;
import com.lowcode.viz.module.dataset.entity.DsDatasetParam;
import com.lowcode.viz.module.dataset.filter.DatasetFilterEvaluator;
import com.lowcode.viz.module.dataset.mapper.DsDatasetFieldMapper;
import com.lowcode.viz.module.dataset.mapper.DsDatasetMapper;
import com.lowcode.viz.module.dataset.mapper.DsDatasetParamMapper;
import com.lowcode.viz.module.dataset.vo.DatasetFieldVO;
import com.lowcode.viz.module.dataset.vo.DatasetOptionVO;
import com.lowcode.viz.module.dataset.vo.DatasetParamVO;
import com.lowcode.viz.module.dataset.vo.DatasetVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 数据集服务：CRUD、字段/参数整体重建、下拉选项。
 * <p>保存前统一做 SQL 安全校验，数据集名称在同一数据源语义下唯一。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DatasetService {

    private static final long DEFAULT_PAGE_SIZE = 10L;

    private static final long MAX_PAGE_SIZE = 100L;

    private final DsDatasetMapper datasetMapper;

    private final DsDatasetFieldMapper fieldMapper;

    private final DsDatasetParamMapper paramMapper;

    private final DataSourceService dataSourceService;

    private final SqlSafetyValidator sqlSafetyValidator;

    private final DatasetFilterEvaluator filterEvaluator;

    /** 分页查询：keyword 匹配名称，datasourceId / status 精确匹配 */
    public PageResult<DatasetVO> page(long pageNum, long pageSize, String keyword,
                                      Long datasourceId, Integer status) {
        long current = Math.max(pageNum, 1L);
        long size = pageSize <= 0 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);

        LambdaQueryWrapper<DsDataset> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.like(DsDataset::getName, keyword.trim());
        }
        if (datasourceId != null) {
            wrapper.eq(DsDataset::getDatasourceId, datasourceId);
        }
        if (status != null) {
            wrapper.eq(DsDataset::getStatus, status);
        }
        wrapper.orderByDesc(DsDataset::getId);

        Page<DsDataset> page = datasetMapper.selectPage(new Page<>(current, size), wrapper);
        List<DatasetVO> records = toVOList(page.getRecords());
        return PageResult.of(page, records);
    }

    /** 详情：含字段与参数元数据 */
    public DatasetVO get(Long id) {
        DsDataset dataset = requireDataset(id);
        return toVOList(List.of(dataset)).get(0);
    }

    /** 新增数据集：校验 SQL 与数据源，字段/参数整体写入 */
    @Transactional(rollbackFor = Exception.class)
    public DatasetVO create(DatasetSaveRequest request) {
        sqlSafetyValidator.validate(request.getSqlText());
        dataSourceService.assertExists(request.getDatasourceId());
        assertNameAvailable(request.getName(), null);
        // 过滤规则先整体校验，避免非法表达式落库
        filterEvaluator.validateRules(request.getFilterRules());

        DsDataset dataset = new DsDataset();
        dataset.setName(request.getName().trim());
        dataset.setDatasourceId(request.getDatasourceId());
        dataset.setSqlText(request.getSqlText());
        dataset.setDescription(request.getDescription());
        dataset.setFilterRules(filterEvaluator.writeRules(request.getFilterRules()));
        dataset.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        datasetMapper.insert(dataset);
        saveChildren(dataset.getId(), request.getFields(), request.getParams());
        log.info("新增数据集: id={}, name={}", dataset.getId(), dataset.getName());
        return get(dataset.getId());
    }

    /** 修改数据集：整体覆盖字段与参数 */
    @Transactional(rollbackFor = Exception.class)
    public DatasetVO update(Long id, DatasetSaveRequest request) {
        requireDataset(id);
        sqlSafetyValidator.validate(request.getSqlText());
        dataSourceService.assertExists(request.getDatasourceId());
        assertNameAvailable(request.getName(), id);
        filterEvaluator.validateRules(request.getFilterRules());

        DsDataset dataset = new DsDataset();
        dataset.setId(id);
        dataset.setName(request.getName().trim());
        dataset.setDatasourceId(request.getDatasourceId());
        dataset.setSqlText(request.getSqlText());
        dataset.setDescription(request.getDescription());
        dataset.setStatus(request.getStatus());
        datasetMapper.updateById(dataset);

        // filter_rules 允许清空，updateById 会忽略 null 字段，需显式 set
        datasetMapper.update(null, new LambdaUpdateWrapper<DsDataset>()
                .eq(DsDataset::getId, id)
                .set(DsDataset::getFilterRules, filterEvaluator.writeRules(request.getFilterRules())));

        // 整体重建：先逻辑删除旧字段/参数，再写入新集合
        fieldMapper.delete(new LambdaQueryWrapper<DsDatasetField>().eq(DsDatasetField::getDatasetId, id));
        paramMapper.delete(new LambdaQueryWrapper<DsDatasetParam>().eq(DsDatasetParam::getDatasetId, id));
        saveChildren(id, request.getFields(), request.getParams());
        log.info("修改数据集: id={}, name={}", id, request.getName());
        return get(id);
    }

    /** 删除数据集：字段与参数一并逻辑删除 */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        requireDataset(id);
        datasetMapper.deleteById(id);
        fieldMapper.delete(new LambdaQueryWrapper<DsDatasetField>().eq(DsDatasetField::getDatasetId, id));
        paramMapper.delete(new LambdaQueryWrapper<DsDatasetParam>().eq(DsDatasetParam::getDatasetId, id));
        log.info("删除数据集: id={}", id);
    }

    /** 启停数据集 */
    public void updateStatus(Long id, Integer status) {
        requireDataset(id);
        DsDataset update = new DsDataset();
        update.setId(id);
        update.setStatus(status);
        datasetMapper.updateById(update);
    }

    /** 数据集下拉选项（登录即可） */
    public List<DatasetOptionVO> options() {
        List<DsDataset> list = datasetMapper.selectList(new LambdaQueryWrapper<DsDataset>()
                .eq(DsDataset::getStatus, 1)
                .orderByAsc(DsDataset::getId));
        return list.stream().map(d -> new DatasetOptionVO(d.getId(), d.getName())).toList();
    }

    /** 校验数据集存在 */
    public DsDataset requireDataset(Long id) {
        DsDataset dataset = datasetMapper.selectById(id);
        if (dataset == null) {
            throw new BusinessException("数据集不存在");
        }
        return dataset;
    }

    /** 名称唯一（同一数据源下不允许重名） */
    private void assertNameAvailable(String name, Long excludeId) {
        LambdaQueryWrapper<DsDataset> wrapper = new LambdaQueryWrapper<DsDataset>()
                .eq(DsDataset::getName, name.trim());
        if (excludeId != null) {
            wrapper.ne(DsDataset::getId, excludeId);
        }
        if (datasetMapper.selectCount(wrapper) > 0) {
            throw new BusinessException("数据集名称已存在");
        }
    }

    /** 写入字段与参数；重复的字段名/参数名直接拒绝 */
    private void saveChildren(Long datasetId, List<DatasetFieldRequest> fields, List<DatasetParamRequest> params) {
        if (fields != null) {
            Set<String> names = new HashSet<>();
            for (DatasetFieldRequest field : fields) {
                if (!names.add(field.getColumnName())) {
                    throw new BusinessException("字段名重复：" + field.getColumnName());
                }
                DsDatasetField entity = new DsDatasetField();
                entity.setDatasetId(datasetId);
                entity.setColumnName(field.getColumnName());
                entity.setColumnLabel(StringUtils.hasText(field.getColumnLabel())
                        ? field.getColumnLabel() : field.getColumnName());
                entity.setDataType(field.getDataType() == null ? "string" : field.getDataType());
                entity.setFieldRole(field.getFieldRole() == null ? "DIMENSION" : field.getFieldRole());
                entity.setFormat(field.getFormat());
                entity.setSortNo(field.getSortNo() == null ? 0 : field.getSortNo());
                fieldMapper.insert(entity);
            }
        }
        if (params != null) {
            Set<String> names = new HashSet<>();
            for (DatasetParamRequest param : params) {
                if (!names.add(param.getParamName())) {
                    throw new BusinessException("参数名重复：" + param.getParamName());
                }
                DsDatasetParam entity = new DsDatasetParam();
                entity.setDatasetId(datasetId);
                entity.setParamName(param.getParamName());
                entity.setParamLabel(StringUtils.hasText(param.getParamLabel())
                        ? param.getParamLabel() : param.getParamName());
                entity.setParamType(param.getParamType() == null ? "STRING" : param.getParamType());
                entity.setDefaultValue(param.getDefaultValue());
                entity.setRequired(Boolean.TRUE.equals(param.getRequired()) ? 1 : 0);
                entity.setSortNo(param.getSortNo() == null ? 0 : param.getSortNo());
                paramMapper.insert(entity);
            }
        }
    }

    /** 批量转换为 VO，字段/参数一次性加载避免 N+1 */
    private List<DatasetVO> toVOList(List<DsDataset> datasets) {
        if (datasets == null || datasets.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> ids = datasets.stream().map(DsDataset::getId).toList();
        Map<Long, String> datasourceNames = dataSourceService.nameMap(
                datasets.stream().map(DsDataset::getDatasourceId).collect(Collectors.toSet()));

        Map<Long, List<DsDatasetField>> fieldMap = fieldMapper.selectList(new LambdaQueryWrapper<DsDatasetField>()
                        .in(DsDatasetField::getDatasetId, ids)
                        .orderByAsc(DsDatasetField::getSortNo)
                        .orderByAsc(DsDatasetField::getId))
                .stream().collect(Collectors.groupingBy(DsDatasetField::getDatasetId));

        Map<Long, List<DsDatasetParam>> paramMap = paramMapper.selectList(new LambdaQueryWrapper<DsDatasetParam>()
                        .in(DsDatasetParam::getDatasetId, ids)
                        .orderByAsc(DsDatasetParam::getSortNo)
                        .orderByAsc(DsDatasetParam::getId))
                .stream().collect(Collectors.groupingBy(DsDatasetParam::getDatasetId));

        return datasets.stream().map(dataset -> toVO(dataset,
                datasourceNames.get(dataset.getDatasourceId()),
                fieldMap.getOrDefault(dataset.getId(), List.of()),
                paramMap.getOrDefault(dataset.getId(), List.of()))).toList();
    }

    private DatasetVO toVO(DsDataset dataset, String datasourceName,
                           List<DsDatasetField> fields, List<DsDatasetParam> params) {
        DatasetVO vo = new DatasetVO();
        vo.setId(dataset.getId());
        vo.setName(dataset.getName());
        vo.setDatasourceId(dataset.getDatasourceId());
        vo.setDatasourceName(datasourceName);
        vo.setSqlText(dataset.getSqlText());
        vo.setDescription(dataset.getDescription());
        vo.setFilterRules(filterEvaluator.readRules(dataset.getFilterRules()));
        vo.setStatus(dataset.getStatus());
        vo.setCreateTime(dataset.getCreateTime());
        vo.setUpdateTime(dataset.getUpdateTime());
        vo.setFields(fields.stream().map(this::toFieldVO).toList());
        vo.setParams(params.stream().map(this::toParamVO).toList());
        return vo;
    }

    private DatasetFieldVO toFieldVO(DsDatasetField entity) {
        DatasetFieldVO vo = new DatasetFieldVO();
        vo.setId(entity.getId());
        vo.setColumnName(entity.getColumnName());
        vo.setColumnLabel(entity.getColumnLabel());
        vo.setDataType(entity.getDataType());
        vo.setFieldRole(entity.getFieldRole());
        vo.setFormat(entity.getFormat());
        vo.setSortNo(entity.getSortNo());
        return vo;
    }

    private DatasetParamVO toParamVO(DsDatasetParam entity) {
        DatasetParamVO vo = new DatasetParamVO();
        vo.setId(entity.getId());
        vo.setParamName(entity.getParamName());
        vo.setParamLabel(entity.getParamLabel());
        vo.setParamType(entity.getParamType());
        vo.setDefaultValue(entity.getDefaultValue());
        vo.setRequired(entity.getRequired() != null && entity.getRequired() == 1);
        vo.setSortNo(entity.getSortNo());
        return vo;
    }

    /** 按数据集 id 加载参数元数据（供预览使用） */
    public List<DsDatasetParam> listParams(Long datasetId) {
        return paramMapper.selectList(new LambdaQueryWrapper<DsDatasetParam>()
                .eq(DsDatasetParam::getDatasetId, datasetId)
                .orderByAsc(DsDatasetParam::getSortNo)
                .orderByAsc(DsDatasetParam::getId));
    }

    /** 按数据集 id 加载字段元数据（供预览使用） */
    public List<DsDatasetField> listFields(Long datasetId) {
        return fieldMapper.selectList(new LambdaQueryWrapper<DsDatasetField>()
                .eq(DsDatasetField::getDatasetId, datasetId)
                .orderByAsc(DsDatasetField::getSortNo)
                .orderByAsc(DsDatasetField::getId));
    }

    /** 批量加载数据集（供其他模块引用校验） */
    public Map<Long, DsDataset> mapByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return new HashMap<>();
        }
        return datasetMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(DsDataset::getId, Function.identity(), (a, b) -> a));
    }
}
