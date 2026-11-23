package com.lowcode.viz.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.module.system.dto.DictDataSaveRequest;
import com.lowcode.viz.module.system.dto.DictTypeSaveRequest;
import com.lowcode.viz.module.system.entity.SysDictData;
import com.lowcode.viz.module.system.entity.SysDictType;
import com.lowcode.viz.module.system.mapper.SysDictDataMapper;
import com.lowcode.viz.module.system.mapper.SysDictTypeMapper;
import com.lowcode.viz.module.system.vo.DictOptionVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 字典服务：字典类型与字典数据的 CRUD、下拉选项。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DictService {

    private static final long MAX_PAGE_SIZE = 100L;

    private final SysDictTypeMapper dictTypeMapper;

    private final SysDictDataMapper dictDataMapper;

    /** 字典类型分页：dictName / dictType 模糊，status 精确 */
    public PageResult<SysDictType> page(long pageNum, long pageSize, String dictName, String dictType, Integer status) {
        long current = pageNum <= 0 ? 1 : pageNum;
        long size = pageSize <= 0 ? 10 : Math.min(pageSize, MAX_PAGE_SIZE);
        LambdaQueryWrapper<SysDictType> wrapper = new LambdaQueryWrapper<SysDictType>()
                .like(StringUtils.hasText(dictName), SysDictType::getDictName, dictName)
                .like(StringUtils.hasText(dictType), SysDictType::getDictType, dictType)
                .eq(status != null, SysDictType::getStatus, status)
                .orderByDesc(SysDictType::getId);
        Page<SysDictType> page = dictTypeMapper.selectPage(new Page<>(current, size), wrapper);
        return PageResult.of(page, page.getRecords());
    }

    /** 新增字典类型：dictType 唯一 */
    public SysDictType createType(DictTypeSaveRequest request) {
        assertDictTypeAvailable(request.getDictType(), null);
        SysDictType entity = new SysDictType();
        entity.setDictName(request.getDictName());
        entity.setDictType(request.getDictType());
        entity.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        entity.setRemark(request.getRemark());
        dictTypeMapper.insert(entity);
        log.info("新增字典类型: id={}, dictType={}", entity.getId(), entity.getDictType());
        return requireType(entity.getId());
    }

    /** 修改字典类型：编码唯一；编码变化时同步字典数据 */
    @Transactional(rollbackFor = Exception.class)
    public SysDictType updateType(Long id, DictTypeSaveRequest request) {
        SysDictType entity = requireType(id);
        String oldType = entity.getDictType();
        assertDictTypeAvailable(request.getDictType(), id);
        entity.setDictName(request.getDictName());
        entity.setDictType(request.getDictType());
        if (request.getStatus() != null) {
            entity.setStatus(request.getStatus());
        }
        entity.setRemark(request.getRemark());
        dictTypeMapper.updateById(entity);
        if (!oldType.equals(request.getDictType())) {
            // 类型编码变化时同步数据项，避免数据悬挂
            com.lowcode.viz.module.system.entity.SysDictData update = new com.lowcode.viz.module.system.entity.SysDictData();
            update.setDictType(request.getDictType());
            dictDataMapper.update(update, new LambdaQueryWrapper<com.lowcode.viz.module.system.entity.SysDictData>()
                    .eq(com.lowcode.viz.module.system.entity.SysDictData::getDictType, oldType));
        }
        return requireType(id);
    }

    /** 删除字典类型，同时逻辑删除其字典数据 */
    @Transactional(rollbackFor = Exception.class)
    public void deleteType(Long id) {
        SysDictType entity = requireType(id);
        dictTypeMapper.deleteById(id);
        dictDataMapper.delete(new LambdaQueryWrapper<SysDictData>().eq(SysDictData::getDictType, entity.getDictType()));
        log.info("删除字典类型: id={}, dictType={}", id, entity.getDictType());
    }

    /** 指定类型的字典数据（不分页） */
    public List<SysDictData> listData(String dictType) {
        return dictDataMapper.selectList(new LambdaQueryWrapper<SysDictData>()
                .eq(SysDictData::getDictType, dictType)
                .orderByAsc(SysDictData::getDictSort)
                .orderByAsc(SysDictData::getId));
    }

    /** 新增字典数据：字典类型必须存在 */
    public SysDictData createData(DictDataSaveRequest request) {
        requireTypeByType(request.getDictType());
        SysDictData entity = new SysDictData();
        entity.setDictType(request.getDictType());
        entity.setDictLabel(request.getDictLabel());
        entity.setDictValue(request.getDictValue());
        entity.setDictSort(request.getDictSort() == null ? 0 : request.getDictSort());
        entity.setTagType(request.getTagType());
        entity.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        entity.setRemark(request.getRemark());
        dictDataMapper.insert(entity);
        return requireData(entity.getId());
    }

    /** 修改字典数据 */
    public SysDictData updateData(Long id, DictDataSaveRequest request) {
        SysDictData entity = requireData(id);
        requireTypeByType(request.getDictType());
        entity.setDictType(request.getDictType());
        entity.setDictLabel(request.getDictLabel());
        entity.setDictValue(request.getDictValue());
        if (request.getDictSort() != null) {
            entity.setDictSort(request.getDictSort());
        }
        entity.setTagType(request.getTagType());
        if (request.getStatus() != null) {
            entity.setStatus(request.getStatus());
        }
        entity.setRemark(request.getRemark());
        dictDataMapper.updateById(entity);
        return requireData(id);
    }

    /** 删除字典数据 */
    public void deleteData(Long id) {
        requireData(id);
        dictDataMapper.deleteById(id);
    }

    /** 下拉选项：仅启用数据，按排序返回 {label,value,tagType} */
    public List<DictOptionVO> options(String dictType) {
        return dictDataMapper.selectList(new LambdaQueryWrapper<SysDictData>()
                        .eq(SysDictData::getDictType, dictType)
                        .eq(SysDictData::getStatus, 1)
                        .orderByAsc(SysDictData::getDictSort)
                        .orderByAsc(SysDictData::getId))
                .stream()
                .map(data -> new DictOptionVO(data.getDictLabel(), data.getDictValue(), data.getTagType()))
                .toList();
    }

    /** 校验字典类型编码未被占用 */
    private void assertDictTypeAvailable(String dictType, Long excludeId) {
        LambdaQueryWrapper<SysDictType> wrapper = new LambdaQueryWrapper<SysDictType>()
                .eq(SysDictType::getDictType, dictType)
                .ne(excludeId != null, SysDictType::getId, excludeId);
        Long count = dictTypeMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException("字典类型已存在");
        }
    }

    private SysDictType requireType(Long id) {
        SysDictType entity = dictTypeMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("字典类型不存在");
        }
        return entity;
    }

    private SysDictType requireTypeByType(String dictType) {
        SysDictType entity = dictTypeMapper.selectOne(new LambdaQueryWrapper<SysDictType>()
                .eq(SysDictType::getDictType, dictType)
                .last("LIMIT 1"));
        if (entity == null) {
            throw new BusinessException("字典类型不存在");
        }
        return entity;
    }

    private SysDictData requireData(Long id) {
        SysDictData entity = dictDataMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("字典数据不存在");
        }
        return entity;
    }
}
