package com.lowcode.viz.module.auth.vo;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 登录成功返回：访问令牌 + 当前用户信息。
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LoginVO {

    private String token;

    private UserInfoVO userInfo;
}
