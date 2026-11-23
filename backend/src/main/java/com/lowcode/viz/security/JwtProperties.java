package com.lowcode.viz.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * JWT 配置项，对应 application.yml 中的 app.jwt：
 * <pre>
 * app:
 *   jwt:
 *     secret: 不少于 32 字节的密钥
 *     expire-minutes: 120
 * </pre>
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    /** 签名密钥（HS256 要求不少于 32 字节） */
    private String secret;

    /** 令牌有效期（分钟） */
    private long expireMinutes = 120;
}
