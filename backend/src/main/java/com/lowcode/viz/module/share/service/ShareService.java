package com.lowcode.viz.module.share.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.module.page.entity.VizPageVersion;
import com.lowcode.viz.module.page.mapper.VizPageVersionMapper;
import com.lowcode.viz.module.page.service.PageService;
import com.lowcode.viz.module.page.service.PageVersionService;
import com.lowcode.viz.module.share.dto.ShareSaveRequest;
import com.lowcode.viz.module.share.dto.ShareUpdateRequest;
import com.lowcode.viz.module.share.entity.VizShare;
import com.lowcode.viz.module.share.mapper.VizShareMapper;
import com.lowcode.viz.module.share.vo.ShareVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 页面分享链接服务（权限码 share:*）。
 * <p>分享指向固定的发布版本；token 为 SecureRandom 生成的 32 位 URL-safe 随机串；
 * PASSWORD 模式的密码以 BCrypt 存储，任何响应都不回显密码。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShareService {

    private static final String MODE_PUBLIC = "PUBLIC";

    private static final String MODE_PASSWORD = "PASSWORD";

    /** 生成 token 的随机字节数：24 字节 -> Base64URL 无填充后 32 字符 */
    private static final int TOKEN_BYTES = 24;

    /** token 冲突时的最大重试次数 */
    private static final int TOKEN_RETRY = 5;

    private static final long DEFAULT_PAGE_SIZE = 10L;

    private static final long MAX_PAGE_SIZE = 100L;

    private final VizShareMapper shareMapper;

    private final VizPageVersionMapper versionMapper;

    private final PageService pageService;

    private final PageVersionService pageVersionService;

    private final PasswordEncoder passwordEncoder;

    private final SecureRandom secureRandom = new SecureRandom();

    /** 分页查询分享链接，pageId 为空时查询全部 */
    public PageResult<ShareVO> page(long pageNum, long pageSize, Long pageId) {
        long current = Math.max(pageNum, 1L);
        long size = pageSize <= 0 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);

        LambdaQueryWrapper<VizShare> wrapper = new LambdaQueryWrapper<>();
        if (pageId != null) {
            wrapper.eq(VizShare::getPageId, pageId);
        }
        wrapper.orderByDesc(VizShare::getId);

        Page<VizShare> page = shareMapper.selectPage(new Page<>(current, size), wrapper);
        Map<Long, Integer> versionNos = versionNoMap(page.getRecords());
        List<ShareVO> records = page.getRecords().stream()
                .map(share -> toVO(share, versionNos.get(share.getVersionId())))
                .toList();
        return PageResult.of(page, records);
    }

    /** 新建分享链接 */
    @Transactional(rollbackFor = Exception.class)
    public ShareVO create(ShareSaveRequest request) {
        pageService.requirePage(request.getPageId());

        VizPageVersion version = request.getVersionId() == null
                ? pageVersionService.latestVersion(request.getPageId())
                : pageVersionService.requireVersion(request.getPageId(), request.getVersionId());

        String accessMode = normalizeMode(request.getAccessMode());
        String encodedPassword = null;
        if (MODE_PASSWORD.equals(accessMode)) {
            encodedPassword = passwordEncoder.encode(requirePassword(request.getPassword()));
        }

        VizShare share = new VizShare();
        share.setPageId(request.getPageId());
        share.setVersionId(version.getId());
        share.setToken(generateUniqueToken());
        share.setAccessMode(accessMode);
        share.setPassword(encodedPassword);
        share.setExpireAt(request.getExpireAt());
        share.setEnabled(1);
        share.setViewCount(0L);
        shareMapper.insert(share);

        log.info("新建分享链接: id={}, pageId={}, versionNo={}, mode={}",
                share.getId(), share.getPageId(), version.getVersionNo(), accessMode);
        return toVO(share, version.getVersionNo());
    }

    /** 修改分享链接：未传字段保持不变；切换为 PUBLIC 时清除密码 */
    @Transactional(rollbackFor = Exception.class)
    public ShareVO update(Long id, ShareUpdateRequest request) {
        VizShare share = requireShare(id);

        if (request.getAccessMode() != null) {
            String accessMode = normalizeMode(request.getAccessMode());
            if (MODE_PUBLIC.equals(accessMode)) {
                share.setPassword(null);
            } else if (StringUtils.hasText(request.getPassword())) {
                share.setPassword(passwordEncoder.encode(requirePassword(request.getPassword())));
            } else if (!StringUtils.hasText(share.getPassword())) {
                throw new BusinessException("PASSWORD 模式必须设置 4-32 位访问密码");
            }
            share.setAccessMode(accessMode);
        } else if (StringUtils.hasText(request.getPassword())) {
            // 仅改密码：要求当前为 PASSWORD 模式
            if (!MODE_PASSWORD.equals(share.getAccessMode())) {
                throw new BusinessException("PUBLIC 模式无需设置访问密码");
            }
            share.setPassword(passwordEncoder.encode(requirePassword(request.getPassword())));
        }

        if (request.getExpireAt() != null) {
            share.setExpireAt(request.getExpireAt());
        }
        if (request.getEnabled() != null) {
            share.setEnabled(request.getEnabled());
        }
        shareMapper.updateById(share);
        log.info("修改分享链接: id={}, mode={}, enabled={}", id, share.getAccessMode(), share.getEnabled());
        return toVO(share, versionNo(share.getVersionId()));
    }

    /** 逻辑删除分享链接 */
    public void delete(Long id) {
        requireShare(id);
        shareMapper.deleteById(id);
        log.info("删除分享链接: id={}", id);
    }

    /** 校验分享存在 */
    public VizShare requireShare(Long id) {
        VizShare share = shareMapper.selectById(id);
        if (share == null) {
            throw new BusinessException("分享链接不存在");
        }
        return share;
    }

    /** 访问模式标准化：仅允许 PUBLIC / PASSWORD */
    public String normalizeMode(String accessMode) {
        String mode = accessMode == null ? "" : accessMode.trim().toUpperCase(Locale.ROOT);
        if (!MODE_PUBLIC.equals(mode) && !MODE_PASSWORD.equals(mode)) {
            throw new BusinessException("访问模式只能为 PUBLIC 或 PASSWORD");
        }
        return mode;
    }

    /** 校验访问密码长度（4-32 位） */
    public String requirePassword(String password) {
        if (!StringUtils.hasText(password) || password.length() < 4 || password.length() > 32) {
            throw new BusinessException("PASSWORD 模式必须设置 4-32 位访问密码");
        }
        return password;
    }

    /** 生成全局唯一的分享 token（32 字符 URL-safe 随机串） */
    private String generateUniqueToken() {
        for (int i = 0; i < TOKEN_RETRY; i++) {
            byte[] bytes = new byte[TOKEN_BYTES];
            secureRandom.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            Long count = shareMapper.selectCount(new LambdaQueryWrapper<VizShare>().eq(VizShare::getToken, token));
            if (count == null || count == 0) {
                return token;
            }
        }
        throw new BusinessException("分享令牌生成失败，请重试");
    }

    private Integer versionNo(Long versionId) {
        if (versionId == null) {
            return null;
        }
        VizPageVersion version = versionMapper.selectById(versionId);
        return version == null ? null : version.getVersionNo();
    }

    private Map<Long, Integer> versionNoMap(List<VizShare> shares) {
        Set<Long> versionIds = shares.stream()
                .map(VizShare::getVersionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (versionIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> result = new HashMap<>();
        for (VizPageVersion version : versionMapper.selectBatchIds(versionIds)) {
            result.put(version.getId(), version.getVersionNo());
        }
        return result;
    }

    private ShareVO toVO(VizShare share, Integer versionNo) {
        ShareVO vo = new ShareVO();
        vo.setId(share.getId());
        vo.setPageId(share.getPageId());
        vo.setVersionId(share.getVersionId());
        vo.setToken(share.getToken());
        vo.setAccessMode(share.getAccessMode());
        vo.setExpireAt(share.getExpireAt());
        vo.setEnabled(share.getEnabled());
        vo.setViewCount(share.getViewCount());
        vo.setVersionNo(versionNo);
        vo.setHasPassword(StringUtils.hasText(share.getPassword()));
        vo.setCreateTime(share.getCreateTime());
        return vo;
    }
}
