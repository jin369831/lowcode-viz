package com.lowcode.viz.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

/**
 * 系统角色实体。
 * <p>内置角色（builtin=1）由系统维护：不可删除、不可修改 code。</p>
 */
@Getter
@Setter
@TableName("sys_role")
public class SysRole extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 角色编码，如 ADMIN */
    private String code;

    /** 角色名称 */
    private String name;

    private String description;

    /** 是否内置：1-是，0-否 */
    private Integer builtin;

    /** 状态：1-启用，0-禁用 */
    private Integer status;

    @TableLogic
    private Integer deleted;
}
