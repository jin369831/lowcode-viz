package com.lowcode.viz.module.share.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 新建分享链接请求。
 */
@Getter
@Setter
@Schema(description = "新建分享链接请求")
public class ShareSaveRequest {

    @NotNull(message = "页面 id 不能为空")
    private Long pageId;

    @Schema(description = "发布版本 id，为空时使用最新发布版本")
    private Long versionId;

    @NotBlank(message = "访问模式不能为空")
    @Pattern(regexp = "PUBLIC|PASSWORD", message = "访问模式只能为 PUBLIC 或 PASSWORD")
    private String accessMode;

    @Size(max = 32, message = "访问密码长度不能超过 32 位")
    @Schema(description = "PASSWORD 模式的访问密码（4-32 位）")
    private String password;

    @Schema(description = "过期时间，为空表示永久")
    private LocalDateTime expireAt;
}
