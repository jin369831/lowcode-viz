package com.lowcode.viz.module.share.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.dataset.dto.ComponentFilterRequest;
import com.lowcode.viz.module.page.entity.VizPageVersion;
import com.lowcode.viz.module.page.mapper.VizPageVersionMapper;
import com.lowcode.viz.module.page.vo.PageComponentVO;
import com.lowcode.viz.module.share.entity.VizShare;
import com.lowcode.viz.module.share.mapper.VizShareMapper;
import com.lowcode.viz.module.share.vo.ViewPageVO;
import com.lowcode.viz.module.share.vo.ViewTicketVO;
import com.lowcode.viz.module.share.vo.ViewVO;
import com.lowcode.viz.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 查看端服务（公开接口 /api/view/**）：按 token 渲染固定发布版本。
 * <p>失效规则：不存在、已逻辑删除、已停用、已过期统一 404「分享链接不存在或已失效」。
 * PASSWORD 模式需先用密码换取 30 分钟 HMAC 票据，请求时通过 X-View-Ticket 头携带；
 * 只有真正返回完整快照时才累加 view_count。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ViewService {

    private static final String MODE_PASSWORD = "PASSWORD";

    private static final String INVALID_MESSAGE = "分享链接不存在或已失效";

    private final VizShareMapper shareMapper;

    private final VizPageVersionMapper versionMapper;

    private final PasswordEncoder passwordEncoder;

    private final JwtUtil jwtUtil;

    private final ObjectMapper objectMapper;

    /**
     * 查看分享页数据。
     *
     * @param token  分享令牌
     * @param ticket 请求头 X-View-Ticket 中的查看票据，可空
     */
    public ViewVO get(String token, String ticket) {
        VizShare share = requireActiveShare(token);
        VizPageVersion version = requireVersion(share);
        JsonNode snapshot = parseSnapshot(version);

        boolean passwordRequired = MODE_PASSWORD.equals(share.getAccessMode());
        boolean unlocked = !passwordRequired || jwtUtil.isValidViewTicket(ticket, share.getId());

        ViewVO vo = new ViewVO();
        vo.setSnapshotVersion(version.getVersionNo());
        vo.setPublishedAt(version.getPublishedAt());
        vo.setExpireAt(share.getExpireAt());
        vo.setNeedPassword(passwordRequired && !unlocked);

        JsonNode pageNode = snapshot == null ? null : snapshot.get("page");
        ViewPageVO page = toPageVO(pageNode);
        vo.setPage(page);
        if (page != null) {
            vo.setPageName(page.getName());
            vo.setCanvas(page.getCanvasJson());
        }

        if (unlocked) {
            vo.setComponents(toComponents(snapshot == null ? null : snapshot.get("components")));
            increaseViewCount(share.getId());
        }
        return vo;
    }

    /**
     * 校验访问密码并签发查看票据。
     *
     * @param token    分享令牌
     * @param password 访问密码
     */
    public ViewTicketVO verify(String token, String password) {
        VizShare share = requireActiveShare(token);
        if (!MODE_PASSWORD.equals(share.getAccessMode())) {
            throw new BusinessException("该分享链接无需访问密码");
        }
        if (!StringUtils.hasText(password)) {
            throw new BusinessException("请输入访问密码");
        }
        if (!StringUtils.hasText(share.getPassword())
                || !passwordEncoder.matches(password, share.getPassword())) {
            throw new BusinessException("访问密码错误");
        }
        return new ViewTicketVO(jwtUtil.generateViewTicket(share.getId()));
    }

    /**
     * 读取仍有效的分享：不存在 / 已删除（逻辑删除自动过滤）/ 停用 / 过期一律 404。
     */
    public VizShare requireActiveShare(String token) {
        VizShare share = StringUtils.hasText(token)
                ? shareMapper.selectOne(new LambdaQueryWrapper<VizShare>()
                        .eq(VizShare::getToken, token)
                        .last("LIMIT 1"))
                : null;
        if (share == null || !Integer.valueOf(1).equals(share.getEnabled())) {
            throw new BusinessException(404, HttpStatus.NOT_FOUND, INVALID_MESSAGE);
        }
        if (share.getExpireAt() != null && share.getExpireAt().isBefore(LocalDateTime.now())) {
            throw new BusinessException(404, HttpStatus.NOT_FOUND, INVALID_MESSAGE);
        }
        return share;
    }

    /**
     * 匿名查看端的取数授权。
     * <p>分享必须有效；PASSWORD 模式必须持有效票据；并且只允许读取快照里真正引用过的数据集，
     * 避免票据被当成任意数据集的读取凭证。</p>
     *
     * @param token     分享令牌
     * @param ticket    请求头 X-View-Ticket，可空
     * @param datasetId 要预览的数据集 id
     */
    public void assertDatasetAccess(String token, String ticket, Long datasetId) {
        VizShare share = requireActiveShare(token);
        if (MODE_PASSWORD.equals(share.getAccessMode()) && !jwtUtil.isValidViewTicket(ticket, share.getId())) {
            throw new BusinessException(401, HttpStatus.UNAUTHORIZED, "请先输入访问密码");
        }
        if (datasetId != null && snapshotDatasetIds(requireVersion(share)).contains(datasetId)) {
            return;
        }
        throw new BusinessException(403, HttpStatus.FORBIDDEN, "该页面未引用此数据集");
    }

    /** 快照里所有组件绑定的数据集 id */
    private Set<Long> snapshotDatasetIds(VizPageVersion version) {        Set<Long> ids = new LinkedHashSet<>();
        JsonNode snapshot = parseSnapshot(version);
        JsonNode components = snapshot == null ? null : snapshot.get("components");
        if (components == null || !components.isArray()) {
            return ids;
        }
        for (JsonNode component : components) {
            JsonNode data = component.get("data");
            if (data != null && data.hasNonNull("datasetId")) {
                ids.add(data.get("datasetId").asLong());
            }
        }
        return ids;
    }

    /**
     * 按组件 uid 从分享快照读取该组件的过滤条件（查看端取数用）。
     *
     * <p>安全要点：条件只从服务端快照读取，忽略客户端传入；组件必须属于该分享页面，
     * 且必须确实引用了路径上的数据集，避免把票据当作任意数据集的读取凭证。</p>
     *
     * @param token        分享令牌
     * @param ticket       PASSWORD 模式的查看票据，可空
     * @param datasetId    要取数的数据集 id
     * @param componentUid 快照中的组件 uid
     */
    public List<ComponentFilterRequest> componentFilters(String token, String ticket,
                                                         Long datasetId, String componentUid) {
        VizShare share = requireActiveShare(token);
        if (MODE_PASSWORD.equals(share.getAccessMode()) && !jwtUtil.isValidViewTicket(ticket, share.getId())) {
            throw new BusinessException(401, HttpStatus.UNAUTHORIZED, "请先输入访问密码");
        }
        JsonNode snapshot = parseSnapshot(requireVersion(share));
        JsonNode components = snapshot == null ? null : snapshot.get("components");
        if (components == null || !components.isArray() || !StringUtils.hasText(componentUid)) {
            throw new BusinessException("组件不存在或不属于该分享页面");
        }
        JsonNode target = null;
        for (JsonNode component : components) {
            if (component.isObject() && componentUid.equals(component.path("uid").asText())) {
                target = component;
                break;
            }
        }
        if (target == null) {
            throw new BusinessException("组件不存在或不属于该分享页面");
        }
        JsonNode data = target.get("data");
        if (datasetId == null || data == null || !data.isObject() || !data.hasNonNull("datasetId")
                || data.get("datasetId").asLong() != datasetId) {
            throw new BusinessException(403, HttpStatus.FORBIDDEN, "该组件未引用此数据集");
        }
        JsonNode filters = data.get("filters");
        if (filters == null || !filters.isArray() || filters.isEmpty()) {
            return List.of();
        }
        try {
            List<ComponentFilterRequest> parsed = objectMapper.convertValue(
                    filters, new TypeReference<List<ComponentFilterRequest>>() { });
            return parsed == null ? List.of() : parsed;
        } catch (IllegalArgumentException e) {
            log.warn("分享快照组件过滤条件解析失败: shareId={}, uid={}", share.getId(), componentUid);
            throw new BusinessException("组件过滤条件错误：过滤条件格式不正确");
        }
    }

    private VizPageVersion requireVersion(VizShare share) {
        VizPageVersion version = share.getVersionId() == null ? null : versionMapper.selectById(share.getVersionId());
        if (version == null) {
            throw new BusinessException(404, HttpStatus.NOT_FOUND, INVALID_MESSAGE);
        }
        return version;
    }

    /** 解析快照 JSON；数据损坏视为链接失效，避免把内部异常暴露给匿名访问者 */
    private JsonNode parseSnapshot(VizPageVersion version) {
        String json = version.getSnapshotJson();
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            log.warn("分享快照解析失败: versionId={}", version.getId());
            throw new BusinessException(404, HttpStatus.NOT_FOUND, INVALID_MESSAGE);
        }
    }

    private ViewPageVO toPageVO(JsonNode pageNode) {
        if (pageNode == null || !pageNode.isObject()) {
            return null;
        }
        ViewPageVO page = new ViewPageVO();
        page.setId(pageNode.hasNonNull("id") ? pageNode.get("id").asLong() : null);
        page.setName(pageNode.hasNonNull("name") ? pageNode.get("name").asText() : null);
        page.setDescription(pageNode.hasNonNull("description") ? pageNode.get("description").asText() : null);
        JsonNode canvas = pageNode.get("canvas");
        page.setCanvasJson(canvas == null || canvas.isNull() ? null : canvas);
        return page;
    }

    /** 快照组件节点 -> 组件视图（与后台编辑端字段一致，不含数据库主键） */
    private List<PageComponentVO> toComponents(JsonNode componentsNode) {
        List<PageComponentVO> components = new ArrayList<>();
        if (componentsNode == null || !componentsNode.isArray()) {
            return components;
        }
        for (JsonNode node : componentsNode) {
            try {
                components.add(objectMapper.treeToValue(node, PageComponentVO.class));
            } catch (JsonProcessingException e) {
                log.warn("分享快照组件解析失败，已跳过: {}", e.getOriginalMessage());
            }
        }
        return components;
    }

    /** 成功返回完整快照后计数 +1，失败不影响访问 */
    private void increaseViewCount(Long shareId) {
        try {
            shareMapper.update(null, new LambdaUpdateWrapper<VizShare>()
                    .eq(VizShare::getId, shareId)
                    .setSql("view_count = view_count + 1"));
        } catch (RuntimeException e) {
            log.warn("分享访问计数失败: shareId={}, reason={}", shareId, e.getMessage());
        }
    }

}
