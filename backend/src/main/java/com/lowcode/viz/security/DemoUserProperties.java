package com.lowcode.viz.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 脚手架阶段的 demo 用户配置，对应 application.yml 中的 app.demo-user。
 * <p>TODO 后续接入数据库认证后删除此类，改为读取 sys_user 表。</p>
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.demo-user")
public class DemoUserProperties {

    private Long id = 1L;

    private String username;

    /** 明文密码，启动时用 BCryptPasswordEncoder 加密后放入内存 */
    private String password;

    private String nickname;

    private List<String> roles = new ArrayList<>(List.of("ADMIN"));
}
