package com.lowcode.viz.module.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * 角色精简信息：用于用户列表中的角色展示、角色下拉选项。
 */
@Getter
@Setter
@Schema(description = "角色精简信息")
public class RoleOptionVO {

    @Schema(description = "角色 id")
    private Long id;

    @Schema(description = "角色编码")
    private String code;

    @Schema(description = "角色名称")
    private String name;

    public RoleOptionVO() {
    }

    public RoleOptionVO(Long id, String code, String name) {
        this.id = id;
        this.code = code;
        this.name = name;
    }
}
