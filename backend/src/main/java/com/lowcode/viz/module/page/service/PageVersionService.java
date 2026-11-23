package com.lowcode.viz.module.page.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.page.entity.VizPageVersion;
import com.lowcode.viz.module.page.mapper.VizPageVersionMapper;
import com.lowcode.viz.module.page.vo.PageDetailVO;
import com.lowcode.viz.module.page.vo.PageVersionDetailVO;
import com.lowcode.viz.module.page.vo.PageVersionVO;
import com.lowcode.viz.module.system.entity.SysUser;
import com.lowcode.viz.module.system.mapper.SysUserMapper;
import com.lowcode.viz.security.LoginUser;
import com.lowcode.viz.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 页面发布版本服务：发布快照、版本列表/详情、按版本恢复。
 * <p>快照一律由服务端按数据库当前数据生成，不信任前端传参；version_no 在页面内递增，
 * 并发写入时由 uk_page_version 唯一索引兜底并重试一次。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PageVersionService {

    private final VizPageVersionMapper versionMapper;

    private final SysUserMapper userMapper;

    private final PageService pageService;

    private final ObjectMapper objectMapper;

    /**
     * 发布页面：生成当前页面+组件的快照并写入新版本。
     *
     * @param pageId 页面 id
     * @param remark 发布备注，可空
     */
    @Transactional(rollbackFor = Exception.class)
    public PageVersionVO publish(Long pageId, String remark) {
        pageService.requirePage(pageId);
        ObjectNode snapshot = pageService.buildSnapshot(pageId);
        String snapshotJson = toJson(snapshot);

        LoginUser loginUser = SecurityUtils.requireCurrentUser();
        VizPageVersion version = new VizPageVersion();
        version.setPageId(pageId);
        version.setVersionNo(nextVersionNo(pageId));
        version.setSnapshotJson(snapshotJson);
        version.setRemark(remark);
        version.setPublishedBy(loginUser.getId());
        version.setPublishedAt(LocalDateTime.now());

        try {
            versionMapper.insert(version);
        } catch (DuplicateKeyException e) {
            // 并发发布会拿到相同 version_no，唯一索引兜底后重试一次
            log.warn("发布版本号冲突，自动重试: pageId={}, versionNo={}", pageId, version.getVersionNo());
            version.setVersionNo(nextVersionNo(pageId));
            versionMapper.insert(version);
        }
        log.info("发布页面: pageId={}, versionNo={}", pageId, version.getVersionNo());
        return toVO(version, loginUser.getNickname() != null ? loginUser.getNickname() : loginUser.getUsername());
    }

    /** 版本列表：按版本号倒序 */
    public List<PageVersionVO> list(Long pageId) {
        pageService.requirePage(pageId);
        List<VizPageVersion> versions = versionMapper.selectList(new LambdaQueryWrapper<VizPageVersion>()
                .eq(VizPageVersion::getPageId, pageId)
                .orderByDesc(VizPageVersion::getVersionNo));
        Map<Long, String> names = publishedNames(versions);
        return versions.stream()
                .map(v -> toVO(v, names.get(v.getPublishedBy())))
                .toList();
    }

    /** 版本详情：返回解析后的快照 JSON */
    public PageVersionDetailVO detail(Long pageId, Long versionId) {
        VizPageVersion version = requireVersion(pageId, versionId);
        PageVersionDetailVO vo = new PageVersionDetailVO();
        fillBase(vo, version, publishedName(version.getPublishedBy()));
        vo.setSnapshot(readJson(version.getSnapshotJson()));
        return vo;
    }

    /** 按版本恢复：把快照写回页面与组件，返回恢复后的页面详情 */
    @Transactional(rollbackFor = Exception.class)
    public PageDetailVO restore(Long pageId, Long versionId) {
        VizPageVersion version = requireVersion(pageId, versionId);
        JsonNode snapshot = readJson(version.getSnapshotJson());
        log.info("恢复页面版本: pageId={}, versionNo={}", pageId, version.getVersionNo());
        return pageService.applySnapshot(pageId, snapshot);
    }

    /** 校验版本存在且属于该页面 */
    public VizPageVersion requireVersion(Long pageId, Long versionId) {
        pageService.requirePage(pageId);
        VizPageVersion version = versionMapper.selectById(versionId);
        if (version == null || !Objects.equals(version.getPageId(), pageId)) {
            throw new BusinessException("版本不存在");
        }
        return version;
    }

    /** 最近一次发布版本；从未发布时抛 400 */
    public VizPageVersion latestVersion(Long pageId) {
        pageService.requirePage(pageId);
        VizPageVersion version = versionMapper.selectOne(new LambdaQueryWrapper<VizPageVersion>()
                .eq(VizPageVersion::getPageId, pageId)
                .orderByDesc(VizPageVersion::getVersionNo)
                .last("LIMIT 1"));
        if (version == null) {
            throw new BusinessException("请先发布页面");
        }
        return version;
    }

    /** 下一个版本号 = 当前最大版本号 + 1 */
    private int nextVersionNo(Long pageId) {
        VizPageVersion latest = versionMapper.selectOne(new LambdaQueryWrapper<VizPageVersion>()
                .eq(VizPageVersion::getPageId, pageId)
                .orderByDesc(VizPageVersion::getVersionNo)
                .last("LIMIT 1"));
        return latest == null || latest.getVersionNo() == null ? 1 : latest.getVersionNo() + 1;
    }

    private Map<Long, String> publishedNames(List<VizPageVersion> versions) {
        Set<Long> userIds = versions.stream()
                .map(VizPageVersion::getPublishedBy)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        for (SysUser user : userMapper.selectBatchIds(userIds)) {
            names.put(user.getId(), displayName(user));
        }
        return names;
    }

    private String publishedName(Long userId) {
        if (userId == null) {
            return null;
        }
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : displayName(user);
    }

    private String displayName(SysUser user) {
        return user.getNickname() == null || user.getNickname().isBlank()
                ? user.getUsername() : user.getNickname();
    }

    private void fillBase(PageVersionVO vo, VizPageVersion version, String publishedByName) {
        vo.setId(version.getId());
        vo.setVersionNo(version.getVersionNo());
        vo.setRemark(version.getRemark());
        vo.setPublishedBy(version.getPublishedBy());
        vo.setPublishedByName(publishedByName);
        vo.setPublishedAt(version.getPublishedAt());
    }

    private void fillBase(PageVersionDetailVO vo, VizPageVersion version, String publishedByName) {
        vo.setId(version.getId());
        vo.setVersionNo(version.getVersionNo());
        vo.setRemark(version.getRemark());
        vo.setPublishedBy(version.getPublishedBy());
        vo.setPublishedByName(publishedByName);
        vo.setPublishedAt(version.getPublishedAt());
    }

    private PageVersionVO toVO(VizPageVersion version, String publishedByName) {
        PageVersionVO vo = new PageVersionVO();
        fillBase(vo, version, publishedByName);
        return vo;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new BusinessException("发布快照序列化失败");
        }
    }

    private JsonNode readJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new BusinessException("发布快照数据损坏");
        }
    }
}
