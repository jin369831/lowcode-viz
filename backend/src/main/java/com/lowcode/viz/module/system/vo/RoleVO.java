package com.lowcode.viz.module.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 角色视图对象。
 */
@Getter
@Setter
@Schema(description = "角色信息")
public class RoleVO {

    private Long id;

    private String code;

    private String name;

    private String description;

    @Schema(description = "是否内置角色：内置角色不可删除、不可修改编码")
    private Boolean builtin;

    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;

    private LocalDateTime createTime;
}
