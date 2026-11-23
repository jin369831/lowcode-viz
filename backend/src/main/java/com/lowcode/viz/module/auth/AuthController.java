package com.lowcode.viz.module.auth;

import com.lowcode.viz.common.Result;
import com.lowcode.viz.module.auth.dto.LoginRequest;
import com.lowcode.viz.module.auth.vo.LoginVO;
import com.lowcode.viz.module.auth.vo.UserInfoVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口。
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /** 登录（公开接口） */
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginRequest request) {
        return Result.success(authService.login(request));
    }

    /** 当前登录用户信息（需要 Bearer Token） */
    @GetMapping("/me")
    public Result<UserInfoVO> me(Authentication authentication) {
        return Result.success(authService.currentUser(authentication));
    }
}
