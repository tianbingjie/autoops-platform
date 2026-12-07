package com.company.ops.asset.service;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class CredentialCipherService {
    private static final String VERSION = "v1";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private final SecureRandom secureRandom = new SecureRandom();
    private final String encodedMasterKey;
    private SecretKeySpec masterKey;

    public CredentialCipherService(@Value("${app.credential.master-key:}") String encodedMasterKey) {
        this.encodedMasterKey = encodedMasterKey;
    }

    @PostConstruct
    void initialize() {
        if (encodedMasterKey == null || encodedMasterKey.isBlank()) {
            throw new IllegalStateException("必须配置 CREDENTIAL_MASTER_KEY（Base64 编码的 32 字节密钥）");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(encodedMasterKey.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("CREDENTIAL_MASTER_KEY 不是有效 Base64", exception);
        }
        if (key.length != 32) {
            throw new IllegalStateException("CREDENTIAL_MASTER_KEY 解码后必须为 32 字节");
        }
        masterKey = new SecretKeySpec(key, "AES");
    }

    public String encrypt(String plaintext, String associatedData) {
        if (plaintext == null) {
            return null;
        }
        byte[] iv = new byte[IV_BYTES];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return VERSION + ":" + Base64.getEncoder().encodeToString(iv) + ":"
                    + Base64.getEncoder().encodeToString(encrypted);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("SSH 凭据加密失败", exception);
        }
    }

    public String decrypt(String ciphertext, String associatedData) {
        if (ciphertext == null) {
            return null;
        }
        String[] parts = ciphertext.split(":", 3);
        if (parts.length != 3 || !VERSION.equals(parts[0])) {
            throw new IllegalStateException("不支持的 SSH 凭据密文版本");
        }
        try {
            byte[] iv = Base64.getDecoder().decode(parts[1]);
            byte[] encrypted = Base64.getDecoder().decode(parts[2]);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("SSH 凭据解密失败，请检查主密钥是否正确", exception);
        }
    }
}
