package com.lowcode.viz.module.page.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 发布版本列表项（契约 §2）。
 */
@Getter
@Setter
@Schema(description = "页面发布版本")
public class PageVersionVO {

    private Long id;

    private Integer versionNo;

    private String remark;

    private Long publishedBy;

    @Schema(description = "发布人展示名（昵称，缺省为登录名）")
    private String publishedByName;

    private LocalDateTime publishedAt;
}
