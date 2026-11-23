package com.lowcode.viz.common;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 审计字段基类：create_by / create_time / update_by / update_time。
 * <p>由 {@link com.lowcode.viz.config.AuditMetaObjectHandler} 在插入、更新时自动填充。</p>
 */
@Getter
@Setter
public abstract class BaseEntity {

    /** 创建人，插入时填充为当前登录用户名，匿名操作填 system */
    @TableField(fill = FieldFill.INSERT)
    private String createBy;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新人 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updateBy;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
