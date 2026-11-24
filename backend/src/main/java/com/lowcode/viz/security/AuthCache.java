package com.lowcode.viz.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 认证快照缓存：缓存 {@link LoginUser}（含角色与权限），减少每次请求重复查库。
 * <p>TTL 由 app.auth.cache-ttl-seconds 控制（默认 60 秒）。用户信息变更时按用户名失效，
 * 角色 / 授权 / 菜单变更时整体失效，从而把权限变更的生效延迟控制在 TTL 之内。</p>
 * <p>使用 ConcurrentHashMap，读多写少；命中过期条目时顺带删除，避免额外清理线程。</p>
 */
@Slf4j
@Component
public class AuthCache {

    private final Map<String, Entry> cache = new ConcurrentHashMap<>();

    private final long ttlMillis;

    public AuthCache(@Value("${app.auth.cache-ttl-seconds:60}") long ttlSeconds) {
        // TTL <= 0 时条目立即过期，等价于关闭缓存（便于测试与紧急关闭）
        this.ttlMillis = Math.max(0L, ttlSeconds) * 1000L;
    }

    /** 缓存条目：认证快照 + 过期时间戳（毫秒） */
    public record Entry(LoginUser user, long expireAt) {
    }

    /** 读取缓存；不存在或已过期返回 null */
    public LoginUser get(String username) {
        if (username == null) {
            return null;
        }
        Entry entry = cache.get(username);
        if (entry == null) {
            return null;
        }
        if (entry.expireAt() <= System.currentTimeMillis()) {
            cache.remove(username, entry);
            return null;
        }
        return entry.user();
    }

    /** 写入缓存，覆盖旧值 */
    public void put(LoginUser user) {
        if (user == null || user.getUsername() == null) {
            return;
        }
        long expireAt = System.currentTimeMillis() + ttlMillis;
        cache.put(user.getUsername(), new Entry(user, expireAt));
    }

    /** 用户维度失效：用户资料 / 密码 / 状态变更时调用 */
    public void evict(String username) {
        if (username != null) {
            cache.remove(username);
            log.debug("认证缓存失效: username={}", username);
        }
    }

    /** 全量失效：角色、菜单授权变更时调用（影响面无法精确定位到单个用户） */
    public void evictAll() {
        int size = cache.size();
        cache.clear();
        log.debug("认证缓存全量失效: {} 条", size);
    }

    /** 当前缓存条目数（监控与测试用） */
    public int size() {
        return cache.size();
    }
}
