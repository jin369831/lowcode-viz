package com.lowcode.viz.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;

/**
 * JWT 工具类（JJWT 0.12.x 新 API）。
 * <p>使用 HS256 对称签名；密钥长度不足 32 字节时启动即失败，避免弱密钥。</p>
 */
@Component
public class JwtUtil {

    /** 自定义 claim：用户角色列表 */
    public static final String CLAIM_ROLES = "roles";

    private final SecretKey secretKey;

    private final long expireMinutes;

    public JwtUtil(JwtProperties properties) {
        String secret = properties.getSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret 长度必须不少于 32 字节");
        }
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireMinutes = properties.getExpireMinutes();
    }

    /**
     * 生成访问令牌。
     *
     * @param username 用户名
     * @param roles    角色列表（不带 ROLE_ 前缀）
     * @return 紧凑格式的 JWT 字符串
     */
    public String generateToken(String username, List<String> roles) {
        Instant now = Instant.now();
        Instant expiration = now.plus(expireMinutes, ChronoUnit.MINUTES);
        return Jwts.builder()
                .subject(username)
                .claim(CLAIM_ROLES, roles)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 解析并校验令牌（签名、格式、有效期）。
     *
     * @throws io.jsonwebtoken.JwtException 令牌非法或已过期
     */
    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** 取出用户名 */
    public String getUsername(String token) {
        return parseToken(token).getSubject();
    }

    /** 取出过期时间 */
    public Date getExpiration(String token) {
        return parseToken(token).getExpiration();
    }

    /** 取出角色列表，claim 缺失或类型异常时返回空列表 */
    @SuppressWarnings("unchecked")
    public List<String> getRoles(String token) {
        Object roles = parseToken(token).get(CLAIM_ROLES);
        if (roles instanceof List<?> list) {
            return (List<String>) list;
        }
        return List.of();
    }
}
