package com.lowcode.viz.module.share.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 修改分享链接请求：字段为空表示保持不变。
 */
@Getter
@Setter
@Schema(description = "修改分享链接请求")
public class ShareUpdateRequest {

    @Pattern(regexp = "PUBLIC|PASSWORD", message = "访问模式只能为 PUBLIC 或 PASSWORD")
    private String accessMode;

    @Size(max = 32, message = "访问密码长度不能超过 32 位")
    @Schema(description = "PASSWORD 模式的新密码（4-32 位），为空表示保留原密码")
    private String password;

    @Schema(description = "过期时间，为空表示不修改")
    private LocalDateTime expireAt;

    @Min(value = 0, message = "状态只能为 0 或 1")
    @Max(value = 1, message = "状态只能为 0 或 1")
    private Integer enabled;
}
