package com.lowcode.viz.common.enums;

/**
 * 操作日志业务类型（与契约 business_type 字段一致）。
 */
public enum BusinessType {

    /** 其它 */
    OTHER,

    /** 新增 */
    INSERT,

    /** 修改 */
    UPDATE,

    /** 删除 */
    DELETE,

    /** 授权 */
    GRANT,

    /** 导出 */
    EXPORT,

    /** 导入 */
    IMPORT
}
