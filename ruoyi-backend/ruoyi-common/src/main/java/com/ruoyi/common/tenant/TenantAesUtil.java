package com.ruoyi.common.tenant;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM 敏感凭证加解密工具（用于镜像库密码、海关API私钥等）
 */
public final class TenantAesUtil
{
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** 默认开发密钥，生产环境务必通过环境变量 SAAS_AES_KEY 覆盖 */
    private static volatile String secretKey = System.getenv("SAAS_AES_KEY") != null && !System.getenv("SAAS_AES_KEY").isBlank()
            ? System.getenv("SAAS_AES_KEY")
            : "SunYun-SaaS-Default-AES256-Key-2026!";

    private TenantAesUtil()
    {
    }

    public static void setSecretKey(String key)
    {
        if (key != null && !key.isBlank())
        {
            secretKey = key;
        }
    }

    public static String encrypt(String plainText)
    {
        if (plainText == null)
        {
            return null;
        }
        try
        {
            byte[] iv = new byte[IV_LENGTH];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, deriveKey(), new GCMParameterSpec(TAG_BITS, iv));
            byte[] cipherBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + cipherBytes.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(cipherBytes, 0, combined, iv.length, cipherBytes.length);
            return Base64.getEncoder().encodeToString(combined);
        }
        catch (Exception e)
        {
            throw new IllegalStateException("敏感信息加密失败", e);
        }
    }

    public static String decrypt(String cipherText)
    {
        if (cipherText == null || cipherText.isBlank())
        {
            return cipherText;
        }
        try
        {
            byte[] combined = Base64.getDecoder().decode(cipherText);
            byte[] iv = new byte[IV_LENGTH];
            byte[] cipherBytes = new byte[combined.length - IV_LENGTH];
            System.arraycopy(combined, 0, iv, 0, IV_LENGTH);
            System.arraycopy(combined, IV_LENGTH, cipherBytes, 0, cipherBytes.length);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(), new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8);
        }
        catch (Exception e)
        {
            throw new IllegalStateException("敏感信息解密失败", e);
        }
    }

    public static String generateStrongPassword(int length)
    {
        final String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789@#%!";
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++)
        {
            sb.append(chars.charAt(RANDOM.nextInt(chars.length())));
        }
        return sb.toString();
    }

    private static SecretKeySpec deriveKey() throws Exception
    {
        MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        byte[] keyBytes = sha256.digest(secretKey.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(keyBytes, "AES");
    }
}
