package com.lowcode.viz.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

/**
 * 菜单/权限实体。
 * <p>type：M-目录，C-菜单，F-按钮；按钮行只承载权限码 perms。</p>
 */
@Getter
@Setter
@TableName("sys_menu")
public class SysMenu extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long parentId;

    private String name;

    /** 类型：M-目录，C-菜单，F-按钮 */
    private String type;

    private String path;

    private String component;

    /** 权限标识，如 system:user:list */
    private String perms;

    private String icon;

    private Integer sort;

    /** 是否显示：1-显示，0-隐藏 */
    private Integer visible;

    private Integer status;

    @TableLogic
    private Integer deleted;
}
