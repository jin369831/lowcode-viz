package com.lowcode.viz.module.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户列表/详情视图对象。
 * <p>注意：绝不包含 password 字段。</p>
 */
@Getter
@Setter
@Schema(description = "用户信息")
public class UserVO {

    private Long id;

    private String username;

    private String nickname;

    private String email;

    private String phone;

    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;

    @Schema(description = "最后登录时间")
    private LocalDateTime lastLoginTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "所属角色")
    private List<RoleOptionVO> roles;
}
