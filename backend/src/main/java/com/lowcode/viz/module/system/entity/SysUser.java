package com.lowcode.viz.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 系统用户实体，对应表 sys_user。
 * <p>注意：密码字段加 {@link JsonIgnore}，保证任何接口都不会把密码序列化给前端。</p>
 */
@Getter
@Setter
@TableName("sys_user")
public class SysUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    /** BCrypt 密码哈希，禁止返回前端 */
    @JsonIgnore
    private String password;

    private String nickname;

    /** 状态：1-启用，0-禁用 */
    private Integer status;

    /** 逻辑删除标记：0-未删除，1-已删除（由 MyBatis-Plus 自动追加过滤条件） */
    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
