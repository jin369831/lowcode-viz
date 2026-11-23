package com.lowcode.viz.datasource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 数据源实体。
 * <p>安全约束：密码只以 AES 密文（password_cipher）落库，绝不保存明文。</p>
 */
@Getter
@Setter
@TableName("ds_datasource")
public class DsDatasource extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    /** 类型，当前仅支持 MYSQL */
    private String type;

    private String host;

    private Integer port;

    private String databaseName;

    private String username;

    /** AES 加密后的密码 */
    private String passwordCipher;

    /** 连接池最大连接数 */
    private Integer poolMax;

    /** 连接池超时时间（秒） */
    private Integer poolTimeout;

    /** 状态：1-启用，0-停用 */
    private Integer status;

    private String remark;

    /** 最近一次连接测试时间 */
    private LocalDateTime lastCheckTime;

    /** 最近一次连接测试是否成功：1-成功，0-失败 */
    private Integer lastCheckOk;

    @TableLogic
    private Integer deleted;
}
