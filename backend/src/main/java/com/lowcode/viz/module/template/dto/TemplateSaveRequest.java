package com.lowcode.viz.module.template.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 手工新建模板请求：直接提交快照 JSON。
 */
@Getter
@Setter
@Schema(description = "模板新建请求")
public class TemplateSaveRequest {

    @NotBlank(message = "模板名称不能为空")
    @Size(max = 128, message = "模板名称不能超过 128 个字符")
    private String name;

    @NotBlank(message = "模板类型不能为空")
    @Pattern(regexp = "PAGE|COMPONENT", message = "模板类型只能为 PAGE 或 COMPONENT")
    private String type;

    private Long categoryId;

    @Size(max = 500, message = "模板描述不能超过 500 个字符")
    private String description;

    @Size(max = 200, message = "标签不能超过 200 个字符")
    private String tags;

    /** 快照，结构见 SnapshotCodec */
    @NotNull(message = "模板快照不能为空")
    private JsonNode snapshot;
}
