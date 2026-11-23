package com.lowcode.viz.module.auth.vo;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * 当前登录用户信息（不含密码等敏感字段）。
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UserInfoVO {

    private Long id;

    private String username;

    private String nickname;

    /** 角色列表，如 ["ADMIN"] */
    private List<String> roles;
}
