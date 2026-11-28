package com.lowcode.viz.module.template.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.template.dto.TemplateCategorySaveRequest;
import com.lowcode.viz.module.template.entity.VizTemplate;
import com.lowcode.viz.module.template.entity.VizTemplateCategory;
import com.lowcode.viz.module.template.mapper.VizTemplateCategoryMapper;
import com.lowcode.viz.module.template.mapper.VizTemplateMapper;
import com.lowcode.viz.module.template.vo.TemplateCategoryVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 模板分类服务：分类只允许 ADMIN 维护，列表对所有登录用户开放。
 */
@Service
@RequiredArgsConstructor
public class TemplateCategoryService {

    private final VizTemplateCategoryMapper categoryMapper;
    private final VizTemplateMapper templateMapper;

    /** 分类列表；onlyEnabled 为 true 时只返回启用分类。 */
    public List<TemplateCategoryVO> list(boolean onlyEnabled) {
        LambdaQueryWrapper<VizTemplateCategory> wrapper = new LambdaQueryWrapper<VizTemplateCategory>()
                .orderByAsc(VizTemplateCategory::getSort)
                .orderByAsc(VizTemplateCategory::getId);
        if (onlyEnabled) {
            wrapper.eq(VizTemplateCategory::getStatus, 1);
        }
        List<VizTemplateCategory> categories = categoryMapper.selectList(wrapper);
        Map<Long, Long> counts = templateCountByCategory();
        return categories.stream()
                .map(category -> toVO(category, counts.getOrDefault(category.getId(), 0L)))
                .toList();
    }

    /** 各分类下的模板数量，用于前端提示「分类下仍有模板，不可删除」。 */
    private Map<Long, Long> templateCountByCategory() {
        LambdaQueryWrapper<VizTemplate> wrapper = new LambdaQueryWrapper<VizTemplate>()
                .select(VizTemplate::getCategoryId)
                .isNotNull(VizTemplate::getCategoryId);
        Map<Long, Long> counts = new HashMap<>();
        for (VizTemplate template : templateMapper.selectList(wrapper)) {
            counts.merge(template.getCategoryId(), 1L, Long::sum);
        }
        return counts;
    }

    /** 新建分类，名称全局唯一。 */
    @Transactional
    public TemplateCategoryVO create(TemplateCategorySaveRequest request) {
        assertNameAvailable(request.getName(), null);
        VizTemplateCategory category = new VizTemplateCategory();
        category.setName(request.getName().trim());
        category.setSort(request.getSort() == null ? 0 : request.getSort());
        category.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        categoryMapper.insert(category);
        return toVO(category);
    }

    /** 修改分类：名称重复、状态、排序。 */
    @Transactional
    public TemplateCategoryVO update(Long id, TemplateCategorySaveRequest request) {
        VizTemplateCategory category = requireCategory(id);
        assertNameAvailable(request.getName(), id);
        category.setName(request.getName().trim());
        if (request.getSort() != null) {
            category.setSort(request.getSort());
        }
        if (request.getStatus() != null) {
            category.setStatus(request.getStatus());
        }
        categoryMapper.updateById(category);
        return toVO(category);
    }

    /** 删除分类：分类下仍有模板时拒绝，避免模板悬空。 */
    @Transactional
    public void delete(Long id) {
        requireCategory(id);
        Long count = templateMapper.selectCount(new LambdaQueryWrapper<VizTemplate>()
                .eq(VizTemplate::getCategoryId, id));
        if (count != null && count > 0) {
            throw new BusinessException("分类下存在模板，无法删除");
        }
        categoryMapper.deleteById(id);
    }

    public VizTemplateCategory requireCategory(Long id) {
        if (id == null) {
            throw new BusinessException("模板分类不存在");
        }
        VizTemplateCategory category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BusinessException("模板分类不存在");
        }
        return category;
    }

    /** 批量取分类名称，列表渲染用。 */
    public Map<Long, String> nameMap(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return categoryMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(VizTemplateCategory::getId, VizTemplateCategory::getName, (a, b) -> a));
    }

    private void assertNameAvailable(String name, Long excludeId) {
        if (!StringUtils.hasText(name)) {
            throw new BusinessException("分类名称不能为空");
        }
        LambdaQueryWrapper<VizTemplateCategory> wrapper = new LambdaQueryWrapper<VizTemplateCategory>()
                .eq(VizTemplateCategory::getName, name.trim());
        if (excludeId != null) {
            wrapper.ne(VizTemplateCategory::getId, excludeId);
        }
        if (categoryMapper.selectCount(wrapper) > 0) {
            throw new BusinessException("分类名称已存在");
        }
    }

    private TemplateCategoryVO toVO(VizTemplateCategory category) {
        return toVO(category, 0L);
    }

    private TemplateCategoryVO toVO(VizTemplateCategory category, long templateCount) {
        TemplateCategoryVO vo = new TemplateCategoryVO();
        vo.setId(category.getId());
        vo.setName(category.getName());
        vo.setSort(category.getSort());
        vo.setStatus(category.getStatus());
        vo.setTemplateCount(templateCount);
        return vo;
    }
}
