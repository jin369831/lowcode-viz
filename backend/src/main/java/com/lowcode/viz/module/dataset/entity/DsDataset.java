package com.lowcode.viz.module.dataset.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据集实体：一段只读 SQL（单条 SELECT/WITH）及其元数据。
 * <p>联合字段/参数表一起描述一个可被图表绑定的查询结果集。</p>
 */
@Getter
@Setter
@TableName("ds_dataset")
public class DsDataset extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 数据集名称，同库内唯一 */
    private String name;

    /** 关联数据源 id */
    private Long datasourceId;

    /** 只读 SQL，只允许单条 SELECT/WITH */
    private String sqlText;

    private String description;

    /** 数据过滤规则 JSON 数组，NULL 表示无规则 */
    private String filterRules;

    /** 状态：1-启用，0-停用 */
    private Integer status;

    @TableLogic
    private Integer deleted;
}
