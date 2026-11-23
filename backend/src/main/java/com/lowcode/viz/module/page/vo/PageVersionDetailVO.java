package com.lowcode.viz.module.page.vo;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 发布版本详情：在列表字段基础上返回解析后的快照 JSON（契约 §2：data.snapshot）。
 */
@Getter
@Setter
@Schema(description = "页面发布版本详情")
public class PageVersionDetailVO {

    private Long id;

    private Integer versionNo;

    private String remark;

    private Long publishedBy;

    @Schema(description = "发布人展示名（昵称，缺省为登录名）")
    private String publishedByName;

    private LocalDateTime publishedAt;

    @Schema(description = "发布时刻整页快照 {page:{...},components:[...]}")
    private JsonNode snapshot;
}
