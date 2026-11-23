package com.lowcode.viz.module.system.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 角色菜单授权请求：覆盖式保存，空数组表示清空。
 */
@Getter
@Setter
public class RoleMenuRequest {

    /** 菜单 id 列表，允许为空数组 */
    private List<Long> menuIds;
}
