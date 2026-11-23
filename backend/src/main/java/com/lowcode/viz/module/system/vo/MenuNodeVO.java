package com.lowcode.viz.module.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 菜单树节点：契约字段 id,parentId,name,path,permission,type,sort,visible,status,children。
 */
@Getter
@Setter
@Schema(description = "菜单树节点")
public class MenuNodeVO {

    private Long id;

    private Long parentId;

    private String name;

    private String path;

    /** 权限标识（数据库列 perms，契约字段名 permission） */
    private String permission;

    /** M-目录，C-菜单，F/BUTTON-按钮 */
    private String type;

    private Integer sort;

    private Integer visible;

    private Integer status;

    private List<MenuNodeVO> children = new ArrayList<>();
}
