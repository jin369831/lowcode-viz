package com.lowcode.viz.security;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JwtUtil 单元测试：验证生成与解析。
 */
class JwtUtilTest {

    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        // 长度不少于 32 字节
        properties.setSecret("unit-test-jwt-secret-key-must-be-at-least-32-bytes");
        properties.setExpireMinutes(60);
        jwtUtil = new JwtUtil(properties);
    }

    @Test
    void generateToken_canBeParsedWithUsernameAndExpiration() {
        String token = jwtUtil.generateToken("admin", List.of("ADMIN"));

        assertThat(token).isNotBlank();

        Claims claims = jwtUtil.parseToken(token);
        assertThat(claims.getSubject()).isEqualTo("admin");
        assertThat(jwtUtil.getUsername(token)).isEqualTo("admin");

        Date expiration = jwtUtil.getExpiration(token);
        assertThat(expiration).isNotNull();
        assertThat(expiration).isAfter(new Date());
        assertThat(jwtUtil.getRoles(token)).containsExactly("ADMIN");
    }

    @Test
    void shortSecret_isRejectedAtStartup() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("too-short");
        properties.setExpireMinutes(60);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new JwtUtil(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32");
    }
}
