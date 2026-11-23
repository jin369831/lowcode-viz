package com.lowcode.viz.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 脚手架阶段的 demo 用户加载服务。
 * <p>这里直接返回自定义的 {@link LoginUser}。注意不要用 InMemoryUserDetailsManager：
 * 它内部会把传入的 UserDetails 包装成 {@code org.springframework.security.core.userdetails.User}，
 * 导致认证成功后 principal 丢失自定义字段（id / nickname），登录接口强转会抛 ClassCastException。</p>
 * <p>TODO 脚手架阶段使用 application.yml 中的 app.demo-user；后续改为从 sys_user 表加载用户与角色。</p>
 */
@Service
public class DemoUserDetailsService implements UserDetailsService {

    /** demo 用户，启动时构建一次（密码已 BCrypt 编码） */
    private final LoginUser demoUser;

    public DemoUserDetailsService(DemoUserProperties demoUserProperties, PasswordEncoder passwordEncoder) {
        // 明文密码在启动时编码一次即可，避免每次登录重复计算
        this.demoUser = new LoginUser(
                demoUserProperties.getId(),
                demoUserProperties.getUsername(),
                passwordEncoder.encode(demoUserProperties.getPassword()),
                demoUserProperties.getNickname(),
                demoUserProperties.getRoles());
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        if (demoUser.getUsername() == null || !demoUser.getUsername().equals(username)) {
            throw new UsernameNotFoundException("用户不存在: " + username);
        }
        return demoUser;
    }
}
