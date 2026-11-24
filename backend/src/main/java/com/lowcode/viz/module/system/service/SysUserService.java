package com.lowcode.viz.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.common.PageResult;
import com.lowcode.viz.module.system.dto.UserCreateRequest;
import com.lowcode.viz.module.system.dto.UserUpdateRequest;
import com.lowcode.viz.module.system.entity.SysRole;
import com.lowcode.viz.module.system.entity.SysUser;
import com.lowcode.viz.module.system.entity.SysUserRole;
import com.lowcode.viz.module.system.mapper.SysRoleMapper;
import com.lowcode.viz.module.system.mapper.SysUserMapper;
import com.lowcode.viz.module.system.mapper.SysUserRoleMapper;
import com.lowcode.viz.module.system.vo.RoleOptionVO;
import com.lowcode.viz.module.system.vo.UserVO;
import com.lowcode.viz.security.AuthCache;
import com.lowcode.viz.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 系统用户服务：分页查询、新增、编辑、删除、重置密码、启停。
 * <p>约束：不能删除当前登录用户，不能禁用当前登录用户。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysUserService {

    /** 分页默认值与上限 */
    private static final long DEFAULT_PAGE_SIZE = 10L;

    private static final long MAX_PAGE_SIZE = 100L;

    private final SysUserMapper userMapper;

    private final SysUserRoleMapper userRoleMapper;

    private final SysRoleMapper roleMapper;

    private final PasswordEncoder passwordEncoder;

    private final AuthCache authCache;

    /**
     * 分页查询用户（keyword 匹配用户名/昵称，status 精确匹配）。
     */
    public PageResult<UserVO> page(long pageNum, long pageSize, String keyword, Integer status) {
        long current = Math.max(pageNum, 1L);
        long size = pageSize <= 0 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            wrapper.and(w -> w.like(SysUser::getUsername, trimmed)
                    .or()
                    .like(SysUser::getNickname, trimmed));
        }
        if (status != null) {
            wrapper.eq(SysUser::getStatus, status);
        }
        wrapper.orderByAsc(SysUser::getId);

        Page<SysUser> page = userMapper.selectPage(new Page<>(current, size), wrapper);
        Map<Long, List<RoleOptionVO>> roleMap = loadRoleMap(
                page.getRecords().stream().map(SysUser::getId).toList());
        List<UserVO> records = page.getRecords().stream()
                .map(user -> toVO(user, roleMap.getOrDefault(user.getId(), List.of())))
                .toList();
        return PageResult.of(page, records);
    }

    /** 新增用户：用户名唯一，密码 BCrypt 加密 */
    @Transactional(rollbackFor = Exception.class)
    public UserVO create(UserCreateRequest request) {
        Long count = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, request.getUsername()));
        if (count != null && count > 0) {
            throw new BusinessException("用户名已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        user.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        userMapper.insert(user);
        saveRoles(user.getId(), request.getRoleIds());
        log.info("新增用户: id={}, username={}", user.getId(), user.getUsername());
        return toVO(requireUser(user.getId()), rolesOf(user.getId()));
    }

    /** 编辑用户：不允许修改用户名与密码；禁止禁用自己 */
    @Transactional(rollbackFor = Exception.class)
    public UserVO update(Long id, UserUpdateRequest request) {
        SysUser user = requireUser(id);
        boolean self = Objects.equals(id, SecurityUtils.requireCurrentUser().getId());
        if (self && request.getStatus() != null && request.getStatus() == 0) {
            throw new BusinessException("不能禁用当前登录用户");
        }
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setNickname(request.getNickname());
        update.setEmail(request.getEmail());
        update.setPhone(request.getPhone());
        update.setStatus(request.getStatus());
        userMapper.updateById(update);
        if (request.getRoleIds() != null) {
            saveRoles(user.getId(), request.getRoleIds());
        }
        // 用户资料 / 角色变更后失效认证快照，避免旧权限继续生效
        authCache.evict(user.getUsername());
        return toVO(requireUser(id), rolesOf(id));
    }

    /** 删除用户（逻辑删除），禁止删除自己 */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SysUser user = requireUser(id);
        if (Objects.equals(id, SecurityUtils.requireCurrentUser().getId())) {
            throw new BusinessException("不能删除当前登录用户");
        }
        userMapper.deleteById(id);
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, id));
        authCache.evict(user.getUsername());
        log.info("删除用户: id={}", id);
    }

    /** 重置密码 */
    public void resetPassword(Long id, String rawPassword) {
        SysUser user = requireUser(id);
        SysUser update = new SysUser();
        update.setId(id);
        update.setPassword(passwordEncoder.encode(rawPassword));
        userMapper.updateById(update);
        authCache.evict(user.getUsername());
        log.info("重置用户密码: id={}", id);
    }

    /** 启停用户，禁止禁用自己 */
    public void updateStatus(Long id, Integer status) {
        SysUser user = requireUser(id);
        if (Objects.equals(id, SecurityUtils.requireCurrentUser().getId()) && status != null && status == 0) {
            throw new BusinessException("不能禁用当前登录用户");
        }
        SysUser update = new SysUser();
        update.setId(id);
        update.setStatus(status);
        userMapper.updateById(update);
        authCache.evict(user.getUsername());
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        return user;
    }

    /** 覆盖式保存用户角色关联 */
    private void saveRoles(Long userId, List<Long> roleIds) {
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId));
        if (roleIds == null || roleIds.isEmpty()) {
            return;
        }
        List<Long> validRoleIds = roleMapper.selectBatchIds(roleIds.stream().filter(Objects::nonNull).distinct().toList())
                .stream()
                .map(SysRole::getId)
                .toList();
        for (Long roleId : validRoleIds) {
            userRoleMapper.insert(new SysUserRole(userId, roleId));
        }
    }

    private List<RoleOptionVO> rolesOf(Long userId) {
        return loadRoleMap(List.of(userId)).getOrDefault(userId, List.of());
    }

    /** 批量加载用户 -> 角色，避免 N+1 查询 */
    private Map<Long, List<RoleOptionVO>> loadRoleMap(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<SysUserRole> links = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                .in(SysUserRole::getUserId, userIds));
        if (links.isEmpty()) {
            return Map.of();
        }
        List<Long> roleIds = links.stream().map(SysUserRole::getRoleId).filter(Objects::nonNull).distinct().toList();
        Map<Long, SysRole> roleMap = roleMapper.selectBatchIds(roleIds).stream()
                .collect(Collectors.toMap(SysRole::getId, Function.identity()));
        Map<Long, List<RoleOptionVO>> result = new java.util.HashMap<>();
        for (SysUserRole link : links) {
            SysRole role = roleMap.get(link.getRoleId());
            if (role == null) {
                continue;
            }
            result.computeIfAbsent(link.getUserId(), key -> new ArrayList<>())
                    .add(new RoleOptionVO(role.getId(), role.getCode(), role.getName()));
        }
        return result;
    }

    private UserVO toVO(SysUser user, List<RoleOptionVO> roles) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setEmail(user.getEmail());
        vo.setPhone(user.getPhone());
        vo.setStatus(user.getStatus());
        vo.setLastLoginTime(user.getLastLoginTime());
        vo.setCreateTime(user.getCreateTime());
        vo.setRoles(roles);
        return vo;
    }
}
