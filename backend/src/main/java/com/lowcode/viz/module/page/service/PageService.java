package com.lowcode.viz.module.page.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.module.page.dto.PageComponentRequest;
import com.lowcode.viz.module.page.dto.PageSaveRequest;
import com.lowcode.viz.module.page.entity.VizComponent;
import com.lowcode.viz.module.page.entity.VizPage;
import com.lowcode.viz.module.page.mapper.VizComponentMapper;
import com.lowcode.viz.module.page.mapper.VizPageMapper;
import com.lowcode.viz.module.page.vo.PageComponentVO;
import com.lowcode.viz.module.page.vo.PageDetailVO;
import com.lowcode.viz.module.page.vo.PageOptionVO;
import com.lowcode.viz.module.page.vo.PageVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 可视化页面服务：页面 CRUD、组件整体重建、下拉选项。
 * <p>组件以 uid 作为页面内唯一标识；保存页面时先逻辑删除旧组件再插入新组件（整体替换）。
 * canvas / props / data 均按 JSON 原样透传，后端不做业务校验。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PageService {

    private static final long DEFAULT_PAGE_SIZE = 10L;

    private static final long MAX_PAGE_SIZE = 100L;

    /** 支持的组件类型（契约 §3） */
    private static final Set<String> COMPONENT_TYPES =
            Set.of("BAR", "LINE", "PIE", "TABLE", "TEXT", "IMAGE", "STAT");

    private final VizPageMapper pageMapper;

    private final VizComponentMapper componentMapper;

    private final ObjectMapper objectMapper;

    /** 分页查询：keyword 匹配名称，status 精确匹配 */
    public PageResult<PageVO> page(long pageNum, long pageSize, String keyword, Integer status) {
        long current = Math.max(pageNum, 1L);
        long size = pageSize <= 0 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);

        LambdaQueryWrapper<VizPage> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.like(VizPage::getName, keyword.trim());
        }
        if (status != null) {
            wrapper.eq(VizPage::getStatus, status);
        }
        wrapper.orderByDesc(VizPage::getId);

        Page<VizPage> page = pageMapper.selectPage(new Page<>(current, size), wrapper);
        List<PageVO> records = page.getRecords().stream()
                .map(p -> toPageVO(p, componentCount(p.getId())))
                .toList();
        return PageResult.of(page, records);
    }

    /** 页面详情：含组件列表 */
    public PageDetailVO get(Long id) {
        VizPage page = requirePage(id);
        return toDetailVO(page, listComponents(id));
    }

    /**
     * 生成发布快照：page 节点来自数据库当前页面信息，components 来自数据库当前组件。
     * <p>结构：{@code {page:{id,name,description,canvas}, components:[{uid,compType,...}]}}。</p>
     */
    public ObjectNode buildSnapshot(Long pageId) {
        VizPage page = requirePage(pageId);

        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode pageNode = root.putObject("page");
        pageNode.put("id", page.getId());
        pageNode.put("name", page.getName());
        pageNode.put("description", page.getDescription());
        JsonNode canvas = readJson(page.getCanvasJson());
        if (canvas == null) {
            pageNode.putNull("canvas");
        } else {
            pageNode.set("canvas", canvas);
        }

        ArrayNode componentsNode = root.putArray("components");
        for (VizComponent component : listComponents(pageId)) {
            componentsNode.add(objectMapper.valueToTree(toComponentVO(component)));
        }
        return root;
    }

    /**
     * 把发布快照写回页面：页面基础信息 + 组件整体重建。
     * <p>用于版本恢复；快照缺失 page 节点时按非法数据拒绝。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public PageDetailVO applySnapshot(Long pageId, JsonNode snapshot) {
        requirePage(pageId);
        JsonNode pageNode = snapshot == null ? null : snapshot.get("page");
        if (pageNode == null || !pageNode.isObject()) {
            throw new BusinessException("发布快照数据无效");
        }

        VizPage update = new VizPage();
        update.setId(pageId);
        if (pageNode.hasNonNull("name")) {
            update.setName(pageNode.get("name").asText());
        }
        update.setDescription(pageNode.hasNonNull("description")
                ? pageNode.get("description").asText() : null);
        if (pageNode.has("canvas")) {
            JsonNode canvas = pageNode.get("canvas");
            update.setCanvasJson(canvas == null || canvas.isNull() ? null : toJson(canvas, "canvas"));
        }
        pageMapper.updateById(update);

        List<PageComponentRequest> components = new ArrayList<>();
        JsonNode componentsNode = snapshot.get("components");
        if (componentsNode != null && componentsNode.isArray()) {
            int index = 0;
            for (JsonNode node : componentsNode) {
                components.add(toComponentRequest(node, index));
                index++;
            }
        }
        replaceComponents(pageId, components);
        log.info("按发布快照恢复页面: pageId={}, componentCount={}", pageId, components.size());
        return get(pageId);
    }

    /** 新建页面：可同时带组件 */
    @Transactional(rollbackFor = Exception.class)
    public PageDetailVO create(PageSaveRequest request) {
        VizPage page = new VizPage();
        page.setName(request.getName().trim());
        page.setDescription(request.getDescription());
        page.setCanvasJson(toJson(request.getCanvas(), "canvas"));
        page.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        pageMapper.insert(page);

        if (request.getComponents() != null) {
            replaceComponents(page.getId(), request.getComponents());
        }
        log.info("新增页面: id={}, name={}", page.getId(), page.getName());
        return get(page.getId());
    }

    /**
     * 修改页面：页面信息与组件整体保存。
     * <p>components 为 null 时不改动已有组件（兼容仅改基础信息的调用）；非 null 时替换式重建。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public PageDetailVO update(Long id, PageSaveRequest request) {
        requirePage(id);

        VizPage page = new VizPage();
        page.setId(id);
        page.setName(request.getName().trim());
        page.setDescription(request.getDescription());
        // canvas 显式传入时覆盖；未传入（null）则保留原画布配置
        if (request.getCanvas() != null && !request.getCanvas().isNull()) {
            page.setCanvasJson(toJson(request.getCanvas(), "canvas"));
        }
        if (request.getStatus() != null) {
            page.setStatus(request.getStatus());
        }
        pageMapper.updateById(page);

        if (request.getComponents() != null) {
            replaceComponents(id, request.getComponents());
        }
        log.info("保存页面: id={}, name={}", id, page.getName());
        return get(id);
    }

    /** 仅保存组件列表（整页替换式） */
    @Transactional(rollbackFor = Exception.class)
    public PageDetailVO saveComponents(Long id, List<PageComponentRequest> components) {
        VizPage page = requirePage(id);
        replaceComponents(id, components);
        log.info("整页保存组件: pageId={}, count={}", id, components.size());
        return get(page.getId());
    }

    /** 删除页面：组件一并逻辑删除 */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        requirePage(id);
        pageMapper.deleteById(id);
        componentMapper.delete(new LambdaQueryWrapper<VizComponent>().eq(VizComponent::getPageId, id));
        log.info("删除页面: id={}", id);
    }

    /** 启用/停用页面 */
    public void updateStatus(Long id, Integer status) {
        requirePage(id);
        VizPage update = new VizPage();
        update.setId(id);
        update.setStatus(status);
        pageMapper.updateById(update);
    }

    /** 页面下拉选项（启用状态） */
    public List<PageOptionVO> options() {
        return pageMapper.selectList(new LambdaQueryWrapper<VizPage>()
                        .eq(VizPage::getStatus, 1)
                        .orderByAsc(VizPage::getId))
                .stream()
                .map(p -> new PageOptionVO(p.getId(), p.getName()))
                .toList();
    }

    /** 校验页面存在 */
    public VizPage requirePage(Long id) {
        VizPage page = pageMapper.selectById(id);
        if (page == null) {
            throw new BusinessException("页面不存在");
        }
        return page;
    }

    /**
     * 组件整体重建：先逻辑删除该页面全部旧组件，再按请求写入新组件。
     * <p>校验组件类型与 uid 页面内唯一；坐标/尺寸的非负校验由请求 DTO 完成。</p>
     */
    private void replaceComponents(Long pageId, List<PageComponentRequest> components) {
        componentMapper.delete(new LambdaQueryWrapper<VizComponent>().eq(VizComponent::getPageId, pageId));

        Set<String> uids = new HashSet<>();
        int index = 0;
        for (PageComponentRequest request : components) {
            String compType = request.getCompType() == null
                    ? "" : request.getCompType().trim().toUpperCase(Locale.ROOT);
            if (!COMPONENT_TYPES.contains(compType)) {
                throw new BusinessException("不支持的组件类型：" + request.getCompType());
            }
            if (StringUtils.hasText(request.getUid()) && !uids.add(request.getUid().trim())) {
                throw new BusinessException("组件 uid 重复：" + request.getUid().trim());
            }

            VizComponent entity = new VizComponent();
            entity.setPageId(pageId);
            entity.setUid(request.getUid().trim());
            entity.setCompType(compType);
            entity.setName(StringUtils.hasText(request.getName()) ? request.getName() : compType);
            entity.setX(request.getX());
            entity.setY(request.getY());
            entity.setW(request.getW());
            entity.setH(request.getH());
            entity.setZIndex(request.getZIndex() == null ? index : request.getZIndex());
            entity.setPropsJson(toJson(request.getProps(), "props"));
            entity.setDataJson(toJson(request.getData(), "data"));
            entity.setSortNo(request.getSortNo() == null ? index : request.getSortNo());
            componentMapper.insert(entity);
            index++;
        }
    }

    /** 统计页面组件数量 */
    public int componentCount(Long pageId) {
        Long count = componentMapper.selectCount(new LambdaQueryWrapper<VizComponent>()
                .eq(VizComponent::getPageId, pageId));
        return count == null ? 0 : count.intValue();
    }

    /** 按展示顺序读取页面组件 */
    private List<VizComponent> listComponents(Long pageId) {
        return componentMapper.selectList(new LambdaQueryWrapper<VizComponent>()
                .eq(VizComponent::getPageId, pageId)
                .orderByAsc(VizComponent::getSortNo)
                .orderByAsc(VizComponent::getId));
    }

    /** 快照中的组件节点 -> 组件保存请求（用于版本恢复） */
    private PageComponentRequest toComponentRequest(JsonNode node, int index) {
        PageComponentRequest request = new PageComponentRequest();
        request.setUid(node.path("uid").asText());
        request.setCompType(node.path("compType").asText());
        request.setName(node.hasNonNull("name") ? node.get("name").asText() : null);
        request.setX(node.path("x").asInt(0));
        request.setY(node.path("y").asInt(0));
        request.setW(node.path("w").asInt(0));
        request.setH(node.path("h").asInt(0));
        request.setZIndex(node.hasNonNull("zIndex") ? node.get("zIndex").asInt() : index);
        request.setProps(node.get("props"));
        request.setData(node.get("data"));
        request.setSortNo(node.hasNonNull("sortNo") ? node.get("sortNo").asInt() : index);
        return request;
    }

    private PageVO toPageVO(VizPage page, int componentCount) {
        PageVO vo = new PageVO();
        vo.setId(page.getId());
        vo.setName(page.getName());
        vo.setDescription(page.getDescription());
        vo.setStatus(page.getStatus());
        vo.setComponentCount(componentCount);
        vo.setCreateTime(page.getCreateTime());
        vo.setUpdateTime(page.getUpdateTime());
        return vo;
    }

    private PageDetailVO toDetailVO(VizPage page, List<VizComponent> components) {
        PageDetailVO vo = new PageDetailVO();
        vo.setId(page.getId());
        vo.setName(page.getName());
        vo.setDescription(page.getDescription());
        vo.setStatus(page.getStatus());
        vo.setCanvas(readJson(page.getCanvasJson()));
        vo.setCreateTime(page.getCreateTime());
        vo.setUpdateTime(page.getUpdateTime());
        vo.setComponents(components.stream().map(this::toComponentVO).toList());
        return vo;
    }

    private PageComponentVO toComponentVO(VizComponent entity) {
        PageComponentVO vo = new PageComponentVO();
        vo.setUid(entity.getUid());
        vo.setCompType(entity.getCompType());
        vo.setName(entity.getName());
        vo.setX(entity.getX());
        vo.setY(entity.getY());
        vo.setW(entity.getW());
        vo.setH(entity.getH());
        vo.setZIndex(entity.getZIndex());
        vo.setProps(readJson(entity.getPropsJson()));
        vo.setData(readJson(entity.getDataJson()));
        return vo;
    }

    /** JSON -> 字符串；null 与 JSON null 都存 null */
    private String toJson(JsonNode node, String field) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new BusinessException("JSON 字段 " + field + " 序列化失败");
        }
    }

    /** 字符串 -> JSON；空值返回 null，解析失败按 null 处理（历史脏数据不阻塞接口） */
    private JsonNode readJson(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            log.warn("页面 JSON 字段解析失败，按空处理: {}", e.getOriginalMessage());
            return null;
        }
    }
}
