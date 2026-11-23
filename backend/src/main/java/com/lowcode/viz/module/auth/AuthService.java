package com.lowcode.viz.module.auth;

import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.common.ResultCode;
import com.lowcode.viz.module.auth.dto.LoginRequest;
import com.lowcode.viz.module.auth.vo.LoginVO;
import com.lowcode.viz.module.auth.vo.UserInfoVO;
import com.lowcode.viz.security.JwtUtil;
import com.lowcode.viz.security.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

/**
 * 认证服务：账号密码校验、JWT 签发、当前用户信息提取。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;

    private final JwtUtil jwtUtil;

    /**
     * 登录：委托 AuthenticationManager 校验密码（BCrypt），成功后签发 JWT。
     * <p>认证失败统一返回 401，不区分“用户不存在”与“密码错误”，避免账号探测。</p>
     */
    public LoginVO login(LoginRequest request) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));
        } catch (AuthenticationException e) {
            // 日志只记录用户名与失败原因，绝不能记录密码
            log.warn("登录失败: username={}, reason={}", request.getUsername(), e.getMessage());
            throw BusinessException.unauthorized("用户名或密码错误");
        }
        LoginUser loginUser = (LoginUser) authentication.getPrincipal();
        String token = jwtUtil.generateToken(loginUser.getUsername(), loginUser.getRoles());
        return new LoginVO(token, toUserInfoVO(loginUser));
    }

    /** 获取当前登录用户信息 */
    public UserInfoVO currentUser(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser loginUser)) {
            throw BusinessException.unauthorized(ResultCode.MSG_UNAUTHORIZED);
        }
        return toUserInfoVO(loginUser);
    }

    private UserInfoVO toUserInfoVO(LoginUser loginUser) {
        return new UserInfoVO(loginUser.getId(), loginUser.getUsername(),
                loginUser.getNickname(), loginUser.getRoles());
    }
}
