package com.lowcode.viz.module.dataset.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据集字段元数据：用于组件字段绑定、展示名与格式化。
 * <p>修改数据集时整体重建（旧记录逻辑删除后重新插入）。</p>
 */
@Getter
@Setter
@TableName("ds_dataset_field")
public class DsDatasetField {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long datasetId;

    /** SQL 结果列名 */
    private String columnName;

    /** 展示名，默认同 columnName */
    private String columnLabel;

    /** 数据类型：string / number / date / boolean */
    private String dataType;

    /** 字段角色：DIMENSION 维度 / MEASURE 指标 */
    private String fieldRole;

    /** 可选格式化：number / percent / date / datetime */
    private String format;

    private Integer sortNo;

    @TableLogic
    private Integer deleted;
}
