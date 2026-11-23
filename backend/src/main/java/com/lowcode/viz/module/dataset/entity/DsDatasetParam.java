package com.lowcode.viz.module.dataset.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据集参数元数据：SQL 中以 :name 占位，预览时按类型绑定为 JDBC ?。
 * <p>修改数据集时整体重建（旧记录逻辑删除后重新插入）。</p>
 */
@Getter
@Setter
@TableName("ds_dataset_param")
public class DsDatasetParam {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long datasetId;

    /** 参数名，形如 :start，只允许字母/数字/下划线 */
    private String paramName;

    /** 展示名 */
    private String paramLabel;

    /** 参数类型：STRING / NUMBER / DATE */
    private String paramType;

    /** 默认值，可空 */
    private String defaultValue;

    /** 是否必填：1-是，0-否 */
    private Integer required;

    private Integer sortNo;

    @TableLogic
    private Integer deleted;
}
