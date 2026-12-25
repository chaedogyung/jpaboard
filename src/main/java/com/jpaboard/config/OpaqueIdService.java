package com.jpaboard.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts internal database primary keys and sensitive identifiers using AES-256-GCM
 * into URL-safe opaque tokens so raw IDs are never exposed to DevTools, HTML DOM, or URLs.
 */
@Component("idCipher")
public class OpaqueIdService {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;

    private final SecretKey secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public OpaqueIdService(@Value("${app.security.id-secret:NovaOtt-AES256-OpaqueId-SecretKey-2026!}") String secret) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha.digest(secret.getBytes(StandardCharsets.UTF_8));
            this.secretKey = new SecretKeySpec(keyBytes, "AES");
        } catch (Exception e) {
            throw new IllegalStateException("Failed to initialize AES key", e);
        }
    }

    public String encryptId(Long id) {
        if (id == null) return "";
        return encrypt(String.valueOf(id));
    }

    public Long decryptId(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("유효하지 않은 요청 토큰입니다.");
        }
        try {
            String plain = decrypt(token.trim());
            return Long.parseLong(plain);
        } catch (Exception e) {
            throw new IllegalArgumentException("잘못되거나 만료된 식별 토큰입니다.");
        }
    }

    public String encrypt(String plainText) {
        if (plainText == null) return "";
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            ByteBuffer buffer = ByteBuffer.allocate(iv.length + encrypted.length);
            buffer.put(iv);
            buffer.put(encrypted);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.array());
        } catch (Exception e) {
            throw new IllegalStateException("암호화 처리 중 오류가 발생했습니다.", e);
        }
    }

    public String decrypt(String token) {
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(token);
            if (decoded.length <= GCM_IV_LENGTH) {
                throw new IllegalArgumentException("토큰 형식이 올바르지 않습니다.");
            }
            byte[] iv = new byte[GCM_IV_LENGTH];
            byte[] cipherBytes = new byte[decoded.length - GCM_IV_LENGTH];
            System.arraycopy(decoded, 0, iv, 0, GCM_IV_LENGTH);
            System.arraycopy(decoded, GCM_IV_LENGTH, cipherBytes, 0, cipherBytes.length);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plain = cipher.doFinal(cipherBytes);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalArgumentException("복호화에 실패했습니다.");
        }
    }
}
