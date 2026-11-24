package com.lowcode.viz.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lowcode.viz.module.system.entity.SysMenu;
import com.lowcode.viz.module.system.entity.SysRole;
import com.lowcode.viz.module.system.entity.SysRoleMenu;
import com.lowcode.viz.module.system.entity.SysUser;
import com.lowcode.viz.module.system.entity.SysUserRole;
import com.lowcode.viz.module.system.mapper.SysMenuMapper;
import com.lowcode.viz.module.system.mapper.SysRoleMapper;
import com.lowcode.viz.module.system.mapper.SysRoleMenuMapper;
import com.lowcode.viz.module.system.mapper.SysUserMapper;
import com.lowcode.viz.module.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Objects;

/**
 * 数据库用户加载：登录认证与 JWT 过滤器共用。
 * <p>每次请求都从数据库重新加载角色与权限，保证权限变更后即时生效。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DbUserDetailsService implements UserDetailsService {

    private final SysUserMapper userMapper;

    private final SysUserRoleMapper userRoleMapper;

    private final SysRoleMapper roleMapper;

    private final SysRoleMenuMapper roleMenuMapper;

    private final SysMenuMapper menuMapper;

    private final AuthCache authCache;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // 先查认证快照缓存（TTL 内命中可省去 5 次查询）
        LoginUser cached = authCache.get(username);
        if (cached != null) {
            return cached;
        }
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username)
                .last("LIMIT 1"));
        if (user == null) {
            // 不区分「用户不存在」与「密码错误」，避免账号枚举
            throw new UsernameNotFoundException("用户名或密码错误");
        }
        List<Long> roleIds = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getUserId, user.getId()))
                .stream()
                .map(SysUserRole::getRoleId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<SysRole> roles = roleIds.isEmpty()
                ? List.of()
                : roleMapper.selectBatchIds(roleIds).stream()
                .filter(role -> role.getStatus() != null && role.getStatus() == 1)
                .toList();
        List<Long> enabledRoleIds = roles.stream().map(SysRole::getId).toList();
        List<String> roleCodes = roles.stream().map(SysRole::getCode).toList();

        List<String> permissions = loadPermissions(enabledRoleIds);

        boolean enabled = user.getStatus() != null && user.getStatus() == 1;
        LoginUser loginUser = new LoginUser(user.getId(), user.getUsername(), user.getPassword(),
                user.getNickname(), user.getAvatar(), roleCodes, permissions, enabled);
        authCache.put(loginUser);
        return loginUser;
    }

    /** 角色 -> 菜单 -> 权限码（去重排序） */
    private List<String> loadPermissions(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return List.of();
        }
        List<Long> menuIds = roleMenuMapper.selectList(new LambdaQueryWrapper<SysRoleMenu>()
                        .in(SysRoleMenu::getRoleId, roleIds))
                .stream()
                .map(SysRoleMenu::getMenuId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (menuIds.isEmpty()) {
            return List.of();
        }
        return menuMapper.selectBatchIds(menuIds).stream()
                .map(SysMenu::getPerms)
                .filter(StringUtils::hasText)
                .distinct()
                .sorted()
                .toList();
    }
}
