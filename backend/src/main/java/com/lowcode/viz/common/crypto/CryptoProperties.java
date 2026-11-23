package com.lowcode.viz.common.crypto;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 敏感数据加密配置。
 * <p>密钥来自 app.crypto.aes-key，生产环境务必通过环境变量覆盖。</p>
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.crypto")
public class CryptoProperties {

    /** AES 口令，通过 SHA-256 派生 128 位密钥 */
    private String aesKey;
}
