package com.lowcode.viz.module.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 当前登录用户信息（契约中的 userInfo）。
 */
@Getter
@Setter
@Schema(description = "当前登录用户信息")
public class UserInfoVO {

    @Schema(description = "用户 id")
    private Long id;

    @Schema(description = "登录名")
    private String username;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "头像地址")
    private String avatar;

    @Schema(description = "角色编码列表，如 ADMIN")
    private List<String> roles;

    @Schema(description = "权限码列表，如 system:user:list")
    private List<String> permissions;

    public UserInfoVO() {
    }

    public UserInfoVO(Long id, String username, String nickname, String avatar,
                      List<String> roles, List<String> permissions) {
        this.id = id;
        this.username = username;
        this.nickname = nickname;
        this.avatar = avatar;
        this.roles = roles;
        this.permissions = permissions;
    }
}
