package com.lowcode.viz.module.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * 分享密码校验通过后签发的查看票据。
 */
@Getter
@Setter
@AllArgsConstructor
@Schema(description = "查看票据")
public class ViewTicketVO {

    @Schema(description = "有效期为 30 分钟的 HMAC 票据，后续请求放入 X-View-Ticket 请求头")
    private String ticket;
}
