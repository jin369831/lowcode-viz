package com.lowcode.viz.module.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 分享链接视图（契约 §3）：不返回密码哈希，只给出 hasPassword。
 */
@Getter
@Setter
@Schema(description = "分享链接")
public class ShareVO {

    private Long id;

    private Long pageId;

    private Long versionId;

    @Schema(description = "访问令牌")
    private String token;

    @Schema(description = "PUBLIC / PASSWORD")
    private String accessMode;

    private LocalDateTime expireAt;

    private Integer enabled;

    private Long viewCount;

    @Schema(description = "固定版本的版本号")
    private Integer versionNo;

    @Schema(description = "是否设置了访问密码")
    private Boolean hasPassword;

    private LocalDateTime createTime;
}
