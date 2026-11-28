package com.lowcode.viz.module.workbench.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lowcode.viz.datasource.entity.DsDatasource;
import com.lowcode.viz.datasource.mapper.DsDatasourceMapper;
import com.lowcode.viz.module.dataset.entity.DsDataset;
import com.lowcode.viz.module.dataset.mapper.DsDatasetMapper;
import com.lowcode.viz.module.page.entity.VizComponent;
import com.lowcode.viz.module.page.entity.VizPage;
import com.lowcode.viz.module.page.mapper.VizComponentMapper;
import com.lowcode.viz.module.page.mapper.VizPageMapper;
import com.lowcode.viz.module.share.mapper.VizShareMapper;
import com.lowcode.viz.module.template.mapper.VizTemplateMapper;
import com.lowcode.viz.module.workbench.vo.RecentDatasetVO;
import com.lowcode.viz.module.workbench.vo.RecentPageVO;
import com.lowcode.viz.module.workbench.vo.WorkbenchCountsVO;
import com.lowcode.viz.module.workbench.vo.WorkbenchSummaryVO;
import com.lowcode.viz.module.workbench.vo.WorkbenchTrendVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 工作台概览：统计数量、近 7 天新建趋势、最近编辑页面/数据集。
 * <p>所有查询都复用现有 Mapper，逻辑删除由 MyBatis-Plus 自动过滤。</p>
 */
@Service
@RequiredArgsConstructor
public class WorkbenchService {

    /** 平台统一展示时区 */
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    /** 趋势天数（含今天） */
    private static final int TREND_DAYS = 7;

    /** 最近记录条数上限 */
    private static final int RECENT_LIMIT = 5;

    private final DsDatasourceMapper datasourceMapper;
    private final DsDatasetMapper datasetMapper;
    private final VizPageMapper pageMapper;
    private final VizComponentMapper componentMapper;
    private final VizTemplateMapper templateMapper;
    private final VizShareMapper shareMapper;

    /**
     * 汇总工作台数据。
     */
    public WorkbenchSummaryVO summary() {
        WorkbenchSummaryVO vo = new WorkbenchSummaryVO();
        vo.setCounts(counts());
        vo.setTrend(trend());
        vo.setRecentPages(recentPages());
        vo.setRecentDatasets(recentDatasets());
        return vo;
    }

    /**
     * 统计逻辑删除之外的全部记录（平台当前为团队共享资源，不区分创建人）。
     */
    private WorkbenchCountsVO counts() {
        WorkbenchCountsVO counts = new WorkbenchCountsVO();
        counts.setDatasources(datasourceMapper.selectCount(null));
        counts.setDatasets(datasetMapper.selectCount(null));
        counts.setPages(pageMapper.selectCount(null));
        counts.setTemplates(templateMapper.selectCount(null));
        counts.setShares(shareMapper.selectCount(null));
        return counts;
    }

    /**
     * 近 7 天（含今天）按 create_time 统计页面与数据集的新建数量，缺失日期补 0。
     */
    private WorkbenchTrendVO trend() {
        LocalDate today = LocalDate.now(ZONE);
        LocalDate startDate = today.minusDays(TREND_DAYS - 1L);
        LocalDateTime start = startDate.atStartOfDay();

        Map<LocalDate, Long> pageCounts = countByDate(
                pageMapper.selectList(new LambdaQueryWrapper<VizPage>()
                        .select(VizPage::getCreateTime)
                        .ge(VizPage::getCreateTime, start)),
                VizPage::getCreateTime);
        Map<LocalDate, Long> datasetCounts = countByDate(
                datasetMapper.selectList(new LambdaQueryWrapper<DsDataset>()
                        .select(DsDataset::getCreateTime)
                        .ge(DsDataset::getCreateTime, start)),
                DsDataset::getCreateTime);

        WorkbenchTrendVO trend = new WorkbenchTrendVO();
        for (int i = 0; i < TREND_DAYS; i++) {
            LocalDate date = startDate.plusDays(i);
            trend.getDates().add(date.toString());
            trend.getPages().add(pageCounts.getOrDefault(date, 0L));
            trend.getDatasets().add(datasetCounts.getOrDefault(date, 0L));
        }
        return trend;
    }

    /** 按自然日聚合记录数（create_time 已按平台时区落库，直接取日期部分即可）。 */
    private <T> Map<LocalDate, Long> countByDate(List<T> rows, Function<T, LocalDateTime> timeGetter) {
        Map<LocalDate, Long> result = new HashMap<>();
        for (T row : rows) {
            LocalDateTime time = timeGetter.apply(row);
            if (time == null) {
                continue;
            }
            result.merge(time.toLocalDate(), 1L, Long::sum);
        }
        return result;
    }

    /**
     * 最近编辑的页面（update_time DESC，最多 5 条），并统计每页组件数。
     */
    private List<RecentPageVO> recentPages() {
        List<VizPage> pages = pageMapper.selectList(new LambdaQueryWrapper<VizPage>()
                .orderByDesc(VizPage::getUpdateTime)
                .orderByDesc(VizPage::getId)
                .last("LIMIT " + RECENT_LIMIT));
        List<RecentPageVO> result = new ArrayList<>(pages.size());
        for (VizPage page : pages) {
            RecentPageVO item = new RecentPageVO();
            item.setId(page.getId());
            item.setName(page.getName());
            item.setStatus(page.getStatus());
            item.setComponentCount(componentMapper.selectCount(new LambdaQueryWrapper<VizComponent>()
                    .eq(VizComponent::getPageId, page.getId())));
            item.setUpdateTime(page.getUpdateTime());
            result.add(item);
        }
        return result;
    }

    /**
     * 最近编辑的数据集（update_time DESC，最多 5 条），数据源已删除时名称返回 null。
     */
    private List<RecentDatasetVO> recentDatasets() {
        List<DsDataset> datasets = datasetMapper.selectList(new LambdaQueryWrapper<DsDataset>()
                .orderByDesc(DsDataset::getUpdateTime)
                .orderByDesc(DsDataset::getId)
                .last("LIMIT " + RECENT_LIMIT));
        if (datasets.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> datasourceIds = datasets.stream()
                .map(DsDataset::getDatasourceId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> datasourceNames = datasourceIds.isEmpty()
                ? Map.of()
                : datasourceMapper.selectBatchIds(datasourceIds).stream()
                .collect(Collectors.toMap(DsDatasource::getId, DsDatasource::getName));
        List<RecentDatasetVO> result = new ArrayList<>(datasets.size());
        for (DsDataset dataset : datasets) {
            RecentDatasetVO item = new RecentDatasetVO();
            item.setId(dataset.getId());
            item.setName(dataset.getName());
            item.setDatasourceName(datasourceNames.get(dataset.getDatasourceId()));
            item.setStatus(dataset.getStatus());
            item.setUpdateTime(dataset.getUpdateTime());
            result.add(item);
        }
        return result;
    }
}
