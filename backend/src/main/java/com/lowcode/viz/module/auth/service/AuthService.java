package com.lowcode.viz.module.auth.service;

import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.auth.dto.LoginRequest;
import com.lowcode.viz.module.auth.vo.LoginVO;
import com.lowcode.viz.module.auth.vo.UserInfoVO;
import com.lowcode.viz.module.system.entity.SysUser;
import com.lowcode.viz.module.system.mapper.SysUserMapper;
import com.lowcode.viz.module.system.service.LoginLogService;
import com.lowcode.viz.security.AuthCache;
import com.lowcode.viz.security.JwtUtil;
import com.lowcode.viz.security.LoginUser;
import com.lowcode.viz.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 认证服务：登录、当前用户信息、修改密码。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;

    private final JwtUtil jwtUtil;

    private final PasswordEncoder passwordEncoder;

    private final SysUserMapper userMapper;

    private final LoginLogService loginLogService;

    private final AuthCache authCache;

    /**
     * 账号密码登录：认证成功后签发 JWT，并刷新最后登录时间。
     * <p>认证失败统一返回 401「用户名或密码错误」，不区分账号不存在与密码错误；
     * 成功与失败都会写入登录日志（不记录密码）。</p>
     */
    public LoginVO login(LoginRequest request) {
        LoginUser loginUser;
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));
            loginUser = (LoginUser) authentication.getPrincipal();
        } catch (DisabledException e) {
            log.warn("登录失败：账号已禁用, username={}", request.getUsername());
            loginLogService.recordFailure(request.getUsername(), "账号已被禁用");
            throw BusinessException.unauthorized("账号已被禁用");
        } catch (AuthenticationException e) {
            // 不打印密码，仅记录用户名
            log.warn("登录失败：用户名或密码错误, username={}", request.getUsername());
            loginLogService.recordFailure(request.getUsername(), "用户名或密码错误");
            throw BusinessException.unauthorized("用户名或密码错误");
        }

        // 刷新最后登录时间
        SysUser update = new SysUser();
        update.setId(loginUser.getId());
        update.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(update);
        loginLogService.recordSuccess(loginUser.getUsername());

        String token = jwtUtil.generateToken(loginUser.getUsername(), loginUser.getRoles());
        return new LoginVO(token, toUserInfo(loginUser));
    }

    /** 当前登录用户信息（数据来自 JWT 过滤器加载的 principal） */
    public UserInfoVO currentUser() {
        return toUserInfo(SecurityUtils.requireCurrentUser());
    }

    /** 修改当前用户密码：校验原密码，禁止与原密码相同 */
    public void changePassword(String oldPassword, String newPassword) {
        LoginUser current = SecurityUtils.requireCurrentUser();
        SysUser user = userMapper.selectById(current.getId());
        if (user == null) {
            throw BusinessException.unauthorized("用户不存在或已被删除");
        }
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BusinessException("原密码错误");
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new BusinessException("新密码不能与原密码相同");
        }
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(update);
        // 密码已变更：失效认证快照，确保后续请求用新凭据重新加载
        authCache.evict(user.getUsername());
        log.info("用户修改密码成功: userId={}", user.getId());
    }

    private UserInfoVO toUserInfo(LoginUser loginUser) {
        return new UserInfoVO(loginUser.getId(), loginUser.getUsername(), loginUser.getNickname(),
                loginUser.getAvatar(), loginUser.getRoles(), loginUser.getPermissions());
    }
}
