package com.lowcode.viz.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 认证快照缓存单元测试：命中、过期、单用户失效与全量失效。
 */
class AuthCacheTest {

    private LoginUser user(String username) {
        return new LoginUser(1L, username, "hash", "昵称", null,
                List.of("VIEWER"), List.of("page:list"), true);
    }

    @Test
    @DisplayName("写入后可在 TTL 内命中")
    void get_returnsCachedUser() {
        AuthCache cache = new AuthCache(60);
        LoginUser user = user("viewer");
        cache.put(user);

        assertThat(cache.get("viewer")).isSameAs(user);
        assertThat(cache.size()).isEqualTo(1);
        assertThat(cache.get("unknown")).isNull();
        assertThat(cache.get(null)).isNull();
    }

    @Test
    @DisplayName("TTL 为 0 时条目立即过期，等价于关闭缓存")
    void get_returnsNull_whenExpired() {
        AuthCache cache = new AuthCache(0);
        cache.put(user("viewer"));

        assertThat(cache.get("viewer")).isNull();
        assertThat(cache.size()).isZero();
    }

    @Test
    @DisplayName("按用户名失效只影响该用户")
    void evict_removesSingleUser() {
        AuthCache cache = new AuthCache(60);
        cache.put(user("viewer"));
        cache.put(user("designer"));

        cache.evict("viewer");

        assertThat(cache.get("viewer")).isNull();
        assertThat(cache.get("designer")).isNotNull();
        assertThat(cache.size()).isEqualTo(1);
    }

    @Test
    @DisplayName("全量失效清空所有条目")
    void evictAll_clearsEverything() {
        AuthCache cache = new AuthCache(60);
        cache.put(user("admin"));
        cache.put(user("viewer"));

        cache.evictAll();

        assertThat(cache.size()).isZero();
        assertThat(cache.get("admin")).isNull();
    }
}
