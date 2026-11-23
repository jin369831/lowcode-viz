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

    /** 自定义 claim：令牌类型（区分登录令牌与分享查看票据） */
    public static final String CLAIM_TOKEN_TYPE = "typ";

    /** 令牌类型：分享查看票据 */
    public static final String TOKEN_TYPE_VIEW = "view";

    /** 分享查看票据前缀：subject = view-share:{shareId} */
    private static final String VIEW_TICKET_SUBJECT_PREFIX = "view-share:";

    /** 分享查看票据有效期（分钟） */
    private static final long VIEW_TICKET_MINUTES = 30;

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

    /**
     * 签发分享查看票据。
     * <p>无状态：subject 绑定 shareId，claim typ=view，HS256 签名，有效期 30 分钟。</p>
     *
     * @param shareId 分享 id
     * @return 紧凑格式的 JWT 票据
     */
    public String generateViewTicket(Long shareId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(VIEW_TICKET_SUBJECT_PREFIX + shareId)
                .claim(CLAIM_TOKEN_TYPE, TOKEN_TYPE_VIEW)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(VIEW_TICKET_MINUTES, ChronoUnit.MINUTES)))
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 校验分享查看票据：签名有效、未过期、类型为 view、且绑定到指定分享。
     *
     * @param ticket  请求头 X-View-Ticket 中的票据
     * @param shareId 期望的分享 id
     * @return 校验通过返回 true
     */
    public boolean isValidViewTicket(String ticket, Long shareId) {
        if (ticket == null || ticket.isBlank() || shareId == null) {
            return false;
        }
        try {
            Claims claims = parseToken(ticket);
            Date expiration = claims.getExpiration();
            return TOKEN_TYPE_VIEW.equals(claims.get(CLAIM_TOKEN_TYPE))
                    && (VIEW_TICKET_SUBJECT_PREFIX + shareId).equals(claims.getSubject())
                    && expiration != null && expiration.after(new Date());
        } catch (RuntimeException e) {
            // 签名错误、格式非法、已过期等统一视为无效票据
            return false;
        }
    }
}
