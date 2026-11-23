package com.lowcode.viz.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 登录用户信息（SecurityContext 中的 principal）。
 * <p>数据来源：sys_user + sys_user_role/sys_role（角色）+ sys_role_menu/sys_menu（权限码）。</p>
 */
@Getter
public class LoginUser implements UserDetails {

    private final Long id;

    private final String username;

    private final String password;

    private final String nickname;

    private final String avatar;

    /** 角色编码列表，如 ADMIN（不带 ROLE_ 前缀） */
    private final List<String> roles;

    /** 权限码列表，如 system:user:list */
    private final List<String> permissions;

    /** 账号是否启用（status=1） */
    private final boolean enabled;

    public LoginUser(Long id,
                     String username,
                     String password,
                     String nickname,
                     String avatar,
                     List<String> roles,
                     List<String> permissions,
                     boolean enabled) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.nickname = nickname;
        this.avatar = avatar;
        this.roles = roles == null ? List.of() : List.copyOf(roles);
        this.permissions = permissions == null ? List.of() : List.copyOf(permissions);
        this.enabled = enabled;
    }

    /**
     * 权限集合：角色生成 ROLE_ 前缀的权限（供 hasRole 使用），权限码原样加入（供 hasAuthority 使用）。
     */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        List<GrantedAuthority> authorities = new ArrayList<>(roles.size() + permissions.size());
        roles.forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
        permissions.forEach(permission -> authorities.add(new SimpleGrantedAuthority(permission)));
        return authorities;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
