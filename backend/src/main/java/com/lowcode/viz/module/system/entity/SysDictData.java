package com.lowcode.viz.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

/**
 * 字典数据项。
 */
@Getter
@Setter
@TableName("sys_dict_data")
public class SysDictData extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属字典类型 */
    private String dictType;

    /** 字典标签 */
    private String dictLabel;

    /** 字典键值 */
    private String dictValue;

    /** 排序 */
    private Integer dictSort;

    /** 标签样式：空/success/info/warning/danger */
    private String tagType;

    /** 1-启用，0-停用 */
    private Integer status;

    private String remark;

    @TableLogic
    private Integer deleted;
}
