package com.lowcode.viz.module.template.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.datasource.entity.DsDatasource;
import com.lowcode.viz.datasource.mapper.DsDatasourceMapper;
import com.lowcode.viz.module.dataset.entity.DsDataset;
import com.lowcode.viz.module.dataset.mapper.DsDatasetMapper;
import com.lowcode.viz.module.page.component.ComponentValidator;
import com.lowcode.viz.module.page.dto.PageComponentRequest;
import com.lowcode.viz.module.page.entity.VizComponent;
import com.lowcode.viz.module.page.entity.VizPage;
import com.lowcode.viz.module.page.mapper.VizComponentMapper;
import com.lowcode.viz.module.page.mapper.VizPageMapper;
import com.lowcode.viz.module.page.service.PageService;
import com.lowcode.viz.module.page.snapshot.ComponentData;
import com.lowcode.viz.module.page.snapshot.PageSnapshot;
import com.lowcode.viz.module.page.snapshot.SnapshotCodec;
import com.lowcode.viz.module.template.dto.TemplateFromPageRequest;
import com.lowcode.viz.module.template.dto.TemplateSaveRequest;
import com.lowcode.viz.module.template.dto.TemplateUpdateRequest;
import com.lowcode.viz.module.template.entity.VizTemplate;
import com.lowcode.viz.module.template.entity.VizTemplateFavorite;
import com.lowcode.viz.module.template.mapper.VizTemplateFavoriteMapper;
import com.lowcode.viz.module.template.mapper.VizTemplateMapper;
import com.lowcode.viz.module.template.vo.TemplateDatasetVO;
import com.lowcode.viz.module.template.vo.TemplateDetailVO;
import com.lowcode.viz.module.template.vo.TemplateFavoriteVO;
import com.lowcode.viz.module.template.vo.TemplateInstantiateVO;
import com.lowcode.viz.module.template.vo.TemplateVO;
import com.lowcode.viz.module.template.vo.UnresolvedBindingVO;
import com.lowcode.viz.security.LoginUser;
import com.lowcode.viz.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 模板市场服务：模板浏览、收藏、从页面沉淀模板、实例化为页面。
 */
@Service
@RequiredArgsConstructor
public class TemplateService {

    private static final long DEFAULT_PAGE_SIZE = 10L;
    private static final long MAX_PAGE_SIZE = 100L;
    private static final String SNAPSHOT_PREFIX = "模板快照校验失败：";

    private final VizTemplateMapper templateMapper;
    private final VizTemplateFavoriteMapper favoriteMapper;
    private final VizPageMapper pageMapper;
    private final VizComponentMapper componentMapper;
    private final DsDatasetMapper datasetMapper;
    private final DsDatasourceMapper datasourceMapper;
    private final SnapshotCodec snapshotCodec;
    private final ComponentValidator componentValidator;
    private final PageService pageService;
    private final TemplateCategoryService categoryService;
    private final ObjectMapper objectMapper;

    /**
     * 模板分页。默认只返回已上架模板；favorite=true 时只看当前用户收藏。
     */
    public PageResult<TemplateVO> page(long pageNum, long pageSize, String keyword, Long categoryId, String type,
                                       Boolean onlyMine, Boolean favorite, Integer status) {
        long pn = Math.max(1L, pageNum);
        long ps = Math.min(Math.max(1L, pageSize), MAX_PAGE_SIZE);

        LoginUser user = SecurityUtils.requireCurrentUser();
        Set<Long> favoriteIds = favoriteIds(user.getId());

        LambdaQueryWrapper<VizTemplate> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(VizTemplate::getStatus, status == null ? 1 : status);
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(q -> q.like(VizTemplate::getName, kw)
                    .or().like(VizTemplate::getDescription, kw)
                    .or().like(VizTemplate::getTags, kw));
        }
        if (categoryId != null) {
            wrapper.eq(VizTemplate::getCategoryId, categoryId);
        }
        if (StringUtils.hasText(type)) {
            wrapper.eq(VizTemplate::getType, type.trim().toUpperCase());
        }
        if (Boolean.TRUE.equals(onlyMine)) {
            wrapper.eq(VizTemplate::getCreateBy, user.getUsername());
        }
        if (Boolean.TRUE.equals(favorite)) {
            if (favoriteIds.isEmpty()) {
                return PageResult.empty(pn, ps);
            }
            wrapper.in(VizTemplate::getId, favoriteIds);
        }
        wrapper.orderByDesc(VizTemplate::getUseCount).orderByDesc(VizTemplate::getId);

        Page<VizTemplate> page = templateMapper.selectPage(new Page<>(pn, ps), wrapper);
        Set<Long> categoryIds = page.getRecords().stream()
                .map(VizTemplate::getCategoryId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> categoryNames = categoryService.nameMap(categoryIds);
        List<TemplateVO> records = page.getRecords().stream()
                .map(t -> toVO(t, categoryNames, favoriteIds.contains(t.getId())))
                .toList();
        return PageResult.of(page, records);
    }

    /** 模板详情：快照、引用数据集、收藏状态与收藏数。 */
    public TemplateDetailVO detail(Long id) {
        VizTemplate template = requireTemplate(id);
        LoginUser user = SecurityUtils.requireCurrentUser();

        TemplateDetailVO vo = new TemplateDetailVO();
        vo.setId(template.getId());
        vo.setName(template.getName());
        vo.setType(template.getType());
        vo.setCategoryId(template.getCategoryId());
        vo.setCategoryName(categoryName(template.getCategoryId()));
        vo.setDescription(template.getDescription());
        vo.setTags(template.getTags());
        vo.setBuiltin(template.getBuiltin());
        vo.setStatus(template.getStatus());
        vo.setUseCount(template.getUseCount());
        vo.setCreateBy(template.getCreateBy());
        vo.setCreateTime(template.getCreateTime());
        vo.setUpdateTime(template.getUpdateTime());
        vo.setSnapshot(parseSnapshotJson(template.getSnapshotJson()));
        vo.setDatasets(parseDatasets(template.getDatasetsJson()));
        vo.setFavorite(isFavorite(id, user.getId()));
        vo.setFavorites(countFavorites(id));
        return vo;
    }

    /** 手工新建模板，快照先经过组件校验。 */
    @Transactional
    public TemplateDetailVO create(TemplateSaveRequest request) {
        PageSnapshot snapshot = validateSnapshot(request.getSnapshot());
        if (request.getCategoryId() != null) {
            categoryService.requireCategory(request.getCategoryId());
        }
        VizTemplate template = new VizTemplate();
        template.setName(request.getName().trim());
        template.setType(normalizeType(request.getType()));
        template.setCategoryId(request.getCategoryId());
        template.setDescription(request.getDescription());
        template.setTags(request.getTags());
        template.setSnapshotJson(writeSnapshot(snapshot));
        template.setDatasetsJson(writeDatasets(collectDatasets(snapshot.components())));
        template.setBuiltin(0);
        template.setStatus(1);
        template.setUseCount(0);
        templateMapper.insert(template);
        return detail(template.getId());
    }

    /** 从已有页面沉淀模板；componentUid 非空时只保存该组件。 */
    @Transactional
    public TemplateDetailVO fromPage(Long pageId, TemplateFromPageRequest request) {
        VizPage page = pageService.requirePage(pageId);
        PageSnapshot pageSnapshot = snapshotCodec.read(pageService.buildSnapshot(pageId));

        List<ComponentData> components = pageSnapshot.components();
        String type = VizTemplate.TYPE_PAGE;
        if (StringUtils.hasText(request.getComponentUid())) {
            String uid = request.getComponentUid().trim();
            components = components.stream().filter(c -> uid.equals(c.uid())).toList();
            if (components.isEmpty()) {
                throw new BusinessException("组件不存在：" + uid);
            }
            type = VizTemplate.TYPE_COMPONENT;
        }
        if (components.isEmpty()) {
            throw new BusinessException("页面暂无组件，无法创建模板");
        }
        PageSnapshot templateSnapshot = new PageSnapshot(SnapshotCodec.LATEST_SCHEMA_VERSION,
                pageSnapshot.page(), components);
        validateComponents(templateSnapshot);

        String name = StringUtils.hasText(request.getName())
                ? request.getName().trim()
                : page.getName() + (VizTemplate.TYPE_COMPONENT.equals(type) ? " 组件" : " 模板");
        if (request.getCategoryId() != null) {
            categoryService.requireCategory(request.getCategoryId());
        }

        VizTemplate template = new VizTemplate();
        template.setName(name);
        template.setType(type);
        template.setCategoryId(request.getCategoryId());
        template.setDescription(StringUtils.hasText(request.getDescription())
                ? request.getDescription() : page.getDescription());
        template.setTags(request.getTags());
        template.setSnapshotJson(writeSnapshot(templateSnapshot));
        template.setDatasetsJson(writeDatasets(collectDatasets(components)));
        template.setSourcePageId(pageId);
        template.setBuiltin(0);
        template.setStatus(1);
        template.setUseCount(0);
        templateMapper.insert(template);
        return detail(template.getId());
    }

    /** 只修改元信息，快照内容保持不变。 */
    @Transactional
    public TemplateDetailVO update(Long id, TemplateUpdateRequest request) {
        VizTemplate template = requireTemplate(id);
        checkModifyPermission(template);

        if (StringUtils.hasText(request.getName())) {
            template.setName(request.getName().trim());
        }
        if (request.getCategoryId() != null) {
            categoryService.requireCategory(request.getCategoryId());
            template.setCategoryId(request.getCategoryId());
        }
        if (request.getDescription() != null) {
            template.setDescription(request.getDescription());
        }
        if (request.getTags() != null) {
            template.setTags(request.getTags());
        }
        if (request.getStatus() != null) {
            template.setStatus(request.getStatus() == 1 ? 1 : 0);
        }
        templateMapper.updateById(template);
        return detail(id);
    }

    /** 逻辑删除；内置模板仅 ADMIN、他人模板仅创建者或 ADMIN。 */
    @Transactional
    public void delete(Long id) {
        VizTemplate template = requireTemplate(id);
        checkModifyPermission(template);
        templateMapper.deleteById(id);
    }

    /** 收藏（幂等）：已收藏不重复插入。 */
    @Transactional
    public TemplateFavoriteVO favorite(Long id) {
        requireTemplate(id);
        LoginUser user = SecurityUtils.requireCurrentUser();
        if (!isFavorite(id, user.getId())) {
            VizTemplateFavorite favorite = new VizTemplateFavorite();
            favorite.setTemplateId(id);
            favorite.setUserId(user.getId());
            favorite.setCreateTime(LocalDateTime.now());
            favoriteMapper.insert(favorite);
        }
        return new TemplateFavoriteVO(true, countFavorites(id));
    }

    /** 取消收藏（幂等）。 */
    @Transactional
    public TemplateFavoriteVO unfavorite(Long id) {
        requireTemplate(id);
        LoginUser user = SecurityUtils.requireCurrentUser();
        favoriteMapper.delete(new LambdaQueryWrapper<VizTemplateFavorite>()
                .eq(VizTemplateFavorite::getTemplateId, id)
                .eq(VizTemplateFavorite::getUserId, user.getId()));
        return new TemplateFavoriteVO(false, countFavorites(id));
    }

    /**
     * 实例化模板：
     * 1) 快照经组件校验；2) 新建 draft 页面（status=0，version=0）；
     * 3) 按「同名 + 同数据源类型」重绑数据集，未匹配置空并返回明细；
     * 4) 组件保持原 uid/位置/属性；5) use_count 原子 +1。
     */
    @Transactional
    public TemplateInstantiateVO instantiate(Long id, String pageName) {
        VizTemplate template = requireTemplate(id);
        JsonNode snapshotNode = parseSnapshotJson(template.getSnapshotJson());
        PageSnapshot snapshot;
        try {
            snapshot = snapshotCodec.read(snapshotNode);
            validateComponents(snapshot);
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new BusinessException(SNAPSHOT_PREFIX + e.getMessage());
        }

        String name = StringUtils.hasText(pageName) ? pageName.trim() : template.getName();
        VizPage page = new VizPage();
        page.setName(name);
        page.setDescription(template.getDescription());
        page.setCanvasJson(snapshot.page().canvas() == null ? null : writeJson(snapshot.page().canvas()));
        page.setStatus(0);
        page.setVersion(0);
        pageMapper.insert(page);

        Map<Long, TemplateDatasetVO> refs = parseDatasets(template.getDatasetsJson()).stream()
                .filter(r -> r.getDatasetId() != null)
                .collect(Collectors.toMap(TemplateDatasetVO::getDatasetId, r -> r, (a, b) -> a, LinkedHashMap::new));
        Map<String, Long> availability = buildAvailability();

        List<UnresolvedBindingVO> unresolved = new ArrayList<>();
        List<ComponentData> components = snapshot.components();
        for (int i = 0; i < components.size(); i++) {
            ComponentData component = components.get(i);
            JsonNode data = rebindData(component, refs, availability, unresolved);
            VizComponent entity = new VizComponent();
            entity.setPageId(page.getId());
            entity.setUid(component.uid());
            entity.setCompType(component.compType());
            entity.setName(component.name());
            entity.setX(component.x());
            entity.setY(component.y());
            entity.setW(component.w());
            entity.setH(component.h());
            entity.setZIndex(component.zIndex());
            entity.setPropsJson(writeJsonOrNull(component.props()));
            entity.setDataJson(writeJsonOrNull(data));
            entity.setSortNo(i);
            componentMapper.insert(entity);
        }

        // 使用次数原子自增，避免并发覆盖
        templateMapper.update(null, new LambdaUpdateWrapper<VizTemplate>()
                .eq(VizTemplate::getId, id)
                .setSql("use_count = use_count + 1"));

        return new TemplateInstantiateVO(page.getId(), unresolved);
    }

    public VizTemplate requireTemplate(Long id) {
        if (id == null) {
            throw new BusinessException("模板不存在");
        }
        VizTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw new BusinessException("模板不存在");
        }
        return template;
    }

    // ------------------------------------------------------------------
    // 内部方法
    // ------------------------------------------------------------------

    /** 校验快照并按契约前缀包装错误文案。 */
    private PageSnapshot validateSnapshot(JsonNode node) {
        PageSnapshot snapshot;
        try {
            snapshot = snapshotCodec.read(node);
        } catch (BusinessException e) {
            throw new BusinessException(SNAPSHOT_PREFIX + e.getMessage());
        }
        if (snapshot.components().isEmpty()) {
            throw new BusinessException(SNAPSHOT_PREFIX + "模板快照至少需要一个组件");
        }
        validateComponents(snapshot);
        return snapshot;
    }

    private void validateComponents(PageSnapshot snapshot) {
        try {
            componentValidator.validateComponents(toRequests(snapshot.components()), snapshot.page().canvas());
        } catch (BusinessException e) {
            throw new BusinessException(SNAPSHOT_PREFIX + e.getMessage());
        }
    }

    private List<PageComponentRequest> toRequests(List<ComponentData> components) {
        List<PageComponentRequest> requests = new ArrayList<>();
        for (ComponentData c : components) {
            PageComponentRequest request = new PageComponentRequest();
            request.setUid(c.uid());
            request.setCompType(c.compType());
            request.setName(c.name());
            request.setX(c.x());
            request.setY(c.y());
            request.setW(c.w());
            request.setH(c.h());
            request.setZIndex(c.zIndex());
            request.setProps(c.props());
            request.setData(c.data());
            requests.add(request);
        }
        return requests;
    }

    /** 组件 data 中的 datasetId 按「同名 + 同数据源类型」重绑；未匹配则置空并记录。 */
    private JsonNode rebindData(ComponentData component, Map<Long, TemplateDatasetVO> refs,
                                Map<String, Long> availability, List<UnresolvedBindingVO> unresolved) {
        if (component.data() == null || !component.data().isObject()) {
            return component.data();
        }
        ObjectNode data = component.data().deepCopy();
        long datasetId = data.path("datasetId").asLong(0L);
        if (datasetId <= 0L) {
            return data;
        }
        TemplateDatasetVO ref = refs.get(datasetId);
        if (ref == null) {
            // 模板没有记录该数据集，保留原值，交由前端提示
            return data;
        }
        Long matched = availability.get(availabilityKey(ref.getDatasetName(), ref.getDatasourceType()));
        if (matched != null) {
            data.put("datasetId", matched);
        } else {
            data.putNull("datasetId");
            unresolved.add(new UnresolvedBindingVO(component.uid(), component.compType(), ref.getDatasetName(),
                    "未找到同名且同数据源类型的数据集"));
        }
        return data;
    }

    /** 当前可见数据集：同名的取 id 最小的一条，按 名称|类型 建索引。 */
    private Map<String, Long> buildAvailability() {
        Map<Long, DsDatasource> datasources = datasourceMapper.selectList(null).stream()
                .collect(Collectors.toMap(DsDatasource::getId, d -> d, (a, b) -> a));
        Map<String, Long> availability = new HashMap<>();
        for (DsDataset dataset : datasetMapper.selectList(new LambdaQueryWrapper<DsDataset>()
                .eq(DsDataset::getStatus, 1).orderByAsc(DsDataset::getId))) {
            DsDatasource datasource = dataset.getDatasourceId() == null ? null : datasources.get(dataset.getDatasourceId());
            String type = datasource == null ? null : datasource.getType();
            availability.putIfAbsent(availabilityKey(dataset.getName(), type), dataset.getId());
        }
        return availability;
    }

    private String availabilityKey(String name, String datasourceType) {
        return (name == null ? "" : name) + "|" + (datasourceType == null ? "" : datasourceType);
    }

    /** 汇总模板组件引用的数据集信息，写入 datasets_json。 */
    private List<TemplateDatasetVO> collectDatasets(List<ComponentData> components) {
        Set<Long> ids = new LinkedHashSet<>();
        for (ComponentData component : components) {
            JsonNode data = component.data();
            if (data != null && data.isObject() && data.path("datasetId").asLong(0L) > 0) {
                ids.add(data.get("datasetId").asLong());
            }
        }
        List<TemplateDatasetVO> datasets = new ArrayList<>();
        for (Long id : ids) {
            DsDataset dataset = datasetMapper.selectById(id);
            if (dataset == null) {
                continue;
            }
            DsDatasource datasource = dataset.getDatasourceId() == null
                    ? null : datasourceMapper.selectById(dataset.getDatasourceId());
            datasets.add(new TemplateDatasetVO(id, dataset.getName(),
                    datasource == null ? null : datasource.getType(),
                    datasource == null ? null : datasource.getName()));
        }
        return datasets;
    }

    private void checkModifyPermission(VizTemplate template) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        boolean admin = user.getRoles() != null && user.getRoles().contains("ADMIN");
        if (admin) {
            return;
        }
        if (Integer.valueOf(1).equals(template.getBuiltin())) {
            throw new BusinessException(403, HttpStatus.FORBIDDEN, "内置模板仅管理员可操作");
        }
        if (!Objects.equals(template.getCreateBy(), user.getUsername())) {
            throw new BusinessException(403, HttpStatus.FORBIDDEN, "只能操作自己创建的模板");
        }
    }

    private Set<Long> favoriteIds(Long userId) {
        return favoriteMapper.selectList(new LambdaQueryWrapper<VizTemplateFavorite>()
                        .eq(VizTemplateFavorite::getUserId, userId))
                .stream().map(VizTemplateFavorite::getTemplateId).collect(Collectors.toSet());
    }

    private boolean isFavorite(Long templateId, Long userId) {
        return favoriteMapper.selectCount(new LambdaQueryWrapper<VizTemplateFavorite>()
                .eq(VizTemplateFavorite::getTemplateId, templateId)
                .eq(VizTemplateFavorite::getUserId, userId)) > 0;
    }

    private long countFavorites(Long templateId) {
        return favoriteMapper.selectCount(new LambdaQueryWrapper<VizTemplateFavorite>()
                .eq(VizTemplateFavorite::getTemplateId, templateId));
    }

    private String normalizeType(String type) {
        String normalized = type == null ? "" : type.trim().toUpperCase();
        if (!VizTemplate.TYPE_PAGE.equals(normalized) && !VizTemplate.TYPE_COMPONENT.equals(normalized)) {
            throw new BusinessException("模板类型只能为 PAGE 或 COMPONENT");
        }
        return normalized;
    }

    private String categoryName(Long categoryId) {
        return categoryId == null ? null : categoryService.nameMap(List.of(categoryId)).get(categoryId);
    }

    private TemplateVO toVO(VizTemplate template, Map<Long, String> categoryNames, boolean favorite) {
        TemplateVO vo = new TemplateVO();
        vo.setId(template.getId());
        vo.setName(template.getName());
        vo.setType(template.getType());
        vo.setCategoryId(template.getCategoryId());
        vo.setCategoryName(template.getCategoryId() == null ? null : categoryNames.get(template.getCategoryId()));
        vo.setDescription(template.getDescription());
        vo.setTags(template.getTags());
        vo.setBuiltin(template.getBuiltin());
        vo.setStatus(template.getStatus());
        vo.setUseCount(template.getUseCount());
        vo.setFavorite(favorite);
        vo.setCreateBy(template.getCreateBy());
        vo.setCreateTime(template.getCreateTime());
        // 市场卡片需要缩略渲染：列表同样返回快照与引用数据集（单个模板 1–3KB，分页 12 条可控）
        vo.setSnapshot(parseSnapshotJson(template.getSnapshotJson()));
        vo.setDatasets(parseDatasets(template.getDatasetsJson()));
        return vo;
    }

    private JsonNode parseSnapshotJson(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            throw new BusinessException("模板快照已损坏");
        }
    }

    private List<TemplateDatasetVO> parseDatasets(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<TemplateDatasetVO>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    private String writeSnapshot(PageSnapshot snapshot) {
        return writeJson(snapshotCodec.write(snapshot));
    }

    private String writeDatasets(List<TemplateDatasetVO> datasets) {
        try {
            return objectMapper.writeValueAsString(datasets);
        } catch (Exception e) {
            throw new BusinessException("模板引用数据集序列化失败");
        }
    }

    private String writeJson(JsonNode node) {
        try {
            return objectMapper.writeValueAsString(node);
        } catch (Exception e) {
            throw new BusinessException("模板快照序列化失败");
        }
    }

    private String writeJsonOrNull(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return writeJson(node);
    }

    /** 供 TemplateSeeder 判断是否已有种子数据。 */
    public long countAll() {
        return templateMapper.selectCount(null);
    }

    /** 供 TemplateSeeder 批量插入内置模板（不经过权限与快照校验）。 */
    @Transactional
    public void insertSeed(VizTemplate template) {
        templateMapper.insert(template);
    }

    /** 供 TemplateSeeder 复用分类名称到 id 的映射。 */
    public Map<String, Long> categoryIdByName() {
        return categoryService.list(false).stream()
                .collect(Collectors.toMap(v -> v.getName(), v -> v.getId(), (a, b) -> a));
    }

    /** 供 TemplateSeeder 使用：把快照对象序列化为 JSON。 */
    public String encodeSnapshot(PageSnapshot snapshot) {
        return writeSnapshot(snapshot);
    }

    /** 供 TemplateSeeder 使用：空数据集清单。 */
    public String emptyDatasetsJson() {
        return "[]";
    }
}
