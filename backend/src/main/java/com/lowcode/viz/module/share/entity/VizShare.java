package com.lowcode.viz.module.share.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lowcode.viz.common.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 页面分享链接实体。
 * <p>token 为 SecureRandom 生成的 URL-safe 随机串；PASSWORD 模式的密码使用 BCrypt 存储，
 * 对外只暴露 hasPassword，绝不回显明文或哈希。</p>
 */
@Getter
@Setter
@TableName("viz_share")
public class VizShare extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long pageId;

    /** 固定的发布版本 id */
    private Long versionId;

    /** 随机 URL-safe 令牌，全局唯一 */
    private String token;

    /** 访问模式：PUBLIC / PASSWORD */
    private String accessMode;

    /** PASSWORD 模式的 BCrypt 密码哈希 */
    private String password;

    /** 过期时间，null 表示永久 */
    private LocalDateTime expireAt;

    /** 状态：1-启用，0-停用 */
    private Integer enabled;

    /** 成功访问次数 */
    private Long viewCount;

    @TableLogic
    private Integer deleted;
}
