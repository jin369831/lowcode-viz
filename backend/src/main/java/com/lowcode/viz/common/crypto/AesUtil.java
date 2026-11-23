package com.lowcode.viz.common.crypto;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES/GCM 加解密工具：用于数据源密码等敏感字段的落库加密。
 * <p>密文格式：Base64(12 字节随机 IV + 密文 + 16 字节认证标签)，同一明文每次加密结果不同。</p>
 */
@Slf4j
@Component
public class AesUtil {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private static final int IV_LENGTH = 12;

    private static final int TAG_LENGTH_BIT = 128;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SecretKeySpec secretKey;

    public AesUtil(CryptoProperties properties) {
        String key = properties.getAesKey();
        if (!StringUtils.hasText(key)) {
            throw new IllegalStateException("app.crypto.aes-key 不能为空");
        }
        this.secretKey = new SecretKeySpec(sha256(key), "AES");
    }

    /**
     * 加密明文。
     *
     * @param plainText 明文，允许为空
     * @return Base64 密文；明文为空时返回 null
     */
    public String encrypt(String plainText) {
        if (plainText == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BIT, iv));
            byte[] cipherBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] result = new byte[iv.length + cipherBytes.length];
            System.arraycopy(iv, 0, result, 0, iv.length);
            System.arraycopy(cipherBytes, 0, result, iv.length, cipherBytes.length);
            return Base64.getEncoder().encodeToString(result);
        } catch (Exception e) {
            // 仅记录异常类型，避免日志中出现明文
            log.error("敏感数据加密失败: {}", e.getClass().getSimpleName());
            throw new IllegalStateException("敏感数据加密失败", e);
        }
    }

    /**
     * 解密密文。
     *
     * @param cipherText Base64 密文
     * @return 明文；密文为空时返回 null
     */
    public String decrypt(String cipherText) {
        if (!StringUtils.hasText(cipherText)) {
            return null;
        }
        try {
            byte[] data = Base64.getDecoder().decode(cipherText);
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(data, 0, iv, 0, IV_LENGTH);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BIT, iv));
            byte[] plainBytes = cipher.doFinal(data, IV_LENGTH, data.length - IV_LENGTH);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.error("敏感数据解密失败: {}", e.getClass().getSimpleName());
            throw new IllegalStateException("敏感数据解密失败", e);
        }
    }

    /** 以 SHA-256 派生 256 位密钥，避免直接使用口令长度不足 */
    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("密钥派生失败", e);
        }
    }
}
