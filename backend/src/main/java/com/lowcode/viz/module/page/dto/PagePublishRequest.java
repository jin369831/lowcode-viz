package com.lowcode.viz.module.page.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 发布页面请求：仅允许填写备注（快照内容由服务端生成）。
 */
@Getter
@Setter
public class PagePublishRequest {

    @Size(max = 255, message = "发布备注不能超过 255 个字符")
    private String remark;
}
