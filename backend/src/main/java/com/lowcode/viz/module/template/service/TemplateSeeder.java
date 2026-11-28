package com.lowcode.viz.module.template.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lowcode.viz.module.page.snapshot.ComponentData;
import com.lowcode.viz.module.page.snapshot.PageMeta;
import com.lowcode.viz.module.page.snapshot.PageSnapshot;
import com.lowcode.viz.module.page.snapshot.SnapshotCodec;
import com.lowcode.viz.module.template.entity.VizTemplate;
import com.lowcode.viz.module.template.entity.VizTemplateCategory;
import com.lowcode.viz.module.template.mapper.VizTemplateCategoryMapper;
import com.lowcode.viz.module.template.mapper.VizTemplateMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 内置模板种子：表为空时写入 4 个分类与 3 个内置整页模板，保证演示环境打开模板市场即有内容。
 * 仅在空表时执行，不覆盖用户数据。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TemplateSeeder implements ApplicationRunner {

    private final VizTemplateCategoryMapper categoryMapper;
    private final VizTemplateMapper templateMapper;
    private final TemplateService templateService;
    private final ObjectMapper objectMapper;

    @Override
    public void run(ApplicationArguments args) {
        seedCategories();
        seedTemplates();
    }

    private void seedCategories() {
        if (categoryMapper.selectCount(null) > 0) {
            return;
        }
        insertCategory("数据分析", 1);
        insertCategory("运营监控", 2);
        insertCategory("销售管理", 3);
        insertCategory("其他", 4);
        log.info("模板分类种子已初始化");
    }

    private void insertCategory(String name, int sort) {
        VizTemplateCategory category = new VizTemplateCategory();
        category.setName(name);
        category.setSort(sort);
        category.setStatus(1);
        categoryMapper.insert(category);
    }

    private void seedTemplates() {
        if (templateMapper.selectCount(null) > 0) {
            return;
        }
        Map<String, Long> categories = templateService.categoryIdByName();

        insertTemplate("销售概览大屏", "按区域汇总的销售概览，包含趋势、结构与明细",
                categories.get("销售管理"), "销售,概览,大屏",
                List.of(
                        component("seed-bar-1", "BAR", "区域销售额", 40, 40, 560, 320, 0,
                                props("title", "区域销售额", "showLegend", true)),
                        component("seed-line-1", "LINE", "月度趋势", 640, 40, 560, 320, 1,
                                props("title", "月度趋势", "smooth", true)),
                        component("seed-table-1", "TABLE", "销售明细", 40, 400, 1160, 400, 2,
                                props("title", "销售明细", "pageSize", 10))));

        insertTemplate("运营指标看板", "核心运营指标与转化漏斗，适合日常监控",
                categories.get("运营监控"), "运营,指标,监控",
                List.of(
                        component("seed-stat-1", "STAT", "今日访问量", 40, 40, 360, 200, 0,
                                props("title", "今日访问量", "unit", "次")),
                        component("seed-stat-2", "STAT", "转化率", 440, 40, 360, 200, 1,
                                props("title", "转化率", "unit", "%")),
                        component("seed-pie-1", "PIE", "渠道占比", 40, 280, 560, 360, 2,
                                props("title", "渠道占比", "donut", true))));

        insertTemplate("趋势分析模板", "通用折线趋势组件组合，可直接替换数据集复用",
                categories.get("数据分析"), "趋势,折线,分析",
                List.of(
                        component("seed-line-2", "LINE", "趋势一", 40, 40, 900, 360, 0,
                                props("title", "趋势一", "smooth", true)),
                        component("seed-line-3", "LINE", "趋势二", 40, 440, 900, 360, 1,
                                props("title", "趋势二", "smooth", false))));

        log.info("内置模板种子已初始化");
    }

    private void insertTemplate(String name, String description, Long categoryId, String tags,
                                List<ComponentData> components) {
        ObjectNode canvas = objectMapper.createObjectNode();
        canvas.put("width", 1920);
        canvas.put("height", 1080);
        canvas.put("background", "#0b1a33");

        PageSnapshot snapshot = new PageSnapshot(SnapshotCodec.LATEST_SCHEMA_VERSION,
                new PageMeta(name, description, canvas), components);

        VizTemplate template = new VizTemplate();
        template.setName(name);
        template.setType(VizTemplate.TYPE_PAGE);
        template.setCategoryId(categoryId);
        template.setDescription(description);
        template.setTags(tags);
        template.setSnapshotJson(templateService.encodeSnapshot(snapshot));
        template.setDatasetsJson(templateService.emptyDatasetsJson());
        template.setBuiltin(1);
        template.setStatus(1);
        template.setUseCount(0);
        templateMapper.insert(template);
    }

    private ComponentData component(String uid, String type, String name, int x, int y, int w, int h,
                                    int zIndex, ObjectNode props) {
        return new ComponentData(uid, type, name, x, y, w, h, zIndex, props, null);
    }

    private ObjectNode props(String key1, Object value1, String key2, Object value2) {
        ObjectNode node = objectMapper.createObjectNode();
        put(node, key1, value1);
        put(node, key2, value2);
        return node;
    }

    private void put(ObjectNode node, String key, Object value) {
        if (value instanceof Boolean b) {
            node.put(key, b);
        } else if (value instanceof Integer i) {
            node.put(key, i);
        } else {
            node.put(key, String.valueOf(value));
        }
    }
}
