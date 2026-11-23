package com.lowcode.viz.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * 登录用户信息（SecurityContext 中的 principal）。
 * <p>脚手架阶段由内存 demo 用户构建，后续可改为从 sys_user 表加载。</p>
 */
@Getter
public class LoginUser implements UserDetails {

    private final Long id;

    private final String username;

    private final String password;

    private final String nickname;

    /** 角色名列表，不带 ROLE_ 前缀 */
    private final List<String> roles;

    public LoginUser(Long id, String username, String password, String nickname, List<String> roles) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.nickname = nickname;
        this.roles = roles == null ? List.of() : List.copyOf(roles);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return roles.stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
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
        return true;
    }
}
