package com.lowcode.viz.security;

import com.lowcode.viz.common.BusinessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * 当前登录用户工具：从 SecurityContext 中读取 LoginUser。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    /** 当前登录用户，未认证时为空 */
    public static Optional<LoginUser> getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser loginUser) {
            return Optional.of(loginUser);
        }
        return Optional.empty();
    }

    /** 当前登录用户名，未认证时为空（审计字段填充用） */
    public static Optional<String> getCurrentUsername() {
        return getCurrentUser().map(LoginUser::getUsername);
    }

    /** 当前登录用户，未认证时抛 401 业务异常 */
    public static LoginUser requireCurrentUser() {
        return getCurrentUser().orElseThrow(() -> BusinessException.unauthorized("未登录或登录已过期"));
    }
}
