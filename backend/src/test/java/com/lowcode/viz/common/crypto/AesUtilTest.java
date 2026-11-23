package com.lowcode.viz.common.crypto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AES 加解密工具单元测试。
 */
class AesUtilTest {

    private AesUtil aesUtil;

    @BeforeEach
    void setUp() {
        CryptoProperties properties = new CryptoProperties();
        properties.setAesKey("lowcode-viz-test-aes-key");
        aesUtil = new AesUtil(properties);
    }

    /** 加解密往返 */
    @Test
    void encryptThenDecrypt_roundTrip() {
        String plain = "P@ssw0rd-中文-123";
        String cipher = aesUtil.encrypt(plain);
        assertThat(cipher).isNotBlank().isNotEqualTo(plain);
        assertThat(aesUtil.decrypt(cipher)).isEqualTo(plain);
    }

    /** 相同明文每次加密结果不同（随机 IV） */
    @Test
    void encryptTwice_producesDifferentCipher() {
        String plain = "same-password";
        assertThat(aesUtil.encrypt(plain)).isNotEqualTo(aesUtil.encrypt(plain));
    }

    /** 空值安全 */
    @Test
    void nullAndBlank_areSafe() {
        assertThat(aesUtil.encrypt(null)).isNull();
        assertThat(aesUtil.decrypt(null)).isNull();
        assertThat(aesUtil.decrypt("")).isNull();
    }

    /** 密文被篡改：解密失败 */
    @Test
    void decryptTamperedCipher_throws() {
        String cipher = aesUtil.encrypt("secret");
        String tampered = cipher.substring(0, cipher.length() - 4) + "AAAA";
        assertThatThrownBy(() -> aesUtil.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
    }
}
