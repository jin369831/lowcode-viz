package com.lowcode.viz.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

/**
 * 参数配置。
 */
@Getter
@Setter
@TableName("sys_config")
public class SysConfig extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 参数名称 */
    private String configName;

    /** 参数键名，唯一 */
    private String configKey;

    /** 参数键值 */
    private String configValue;

    /** 类型：SYSTEM/BIZ */
    private String configType;

    private String remark;

    @TableLogic
    private Integer deleted;
}
