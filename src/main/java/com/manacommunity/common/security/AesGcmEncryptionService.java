package com.manacommunity.common.security;

import com.manacommunity.common.exception.EncryptionException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Base64;

/**
 * Enterprise-grade AES-256-GCM authenticated encryption service.
 * Used for database column-level encryption (PII, Financials, MFA secrets)
 * with a unique 12-byte IV per encryption operation.
 */
@Slf4j
@Service
public class AesGcmEncryptionService {

    private static final int SALT_LENGTH = 16;
    private static final int IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final int KEY_LENGTH = 256;
    private static final int ITERATIONS = 65536;

    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${app.security.encryption.master-password:#{null}}")
    private String masterPassword;

    @Autowired(required = false)
    private Environment environment;

    public AesGcmEncryptionService() {
    }

    public AesGcmEncryptionService(String masterPassword) {
        this.masterPassword = masterPassword;
    }

    @PostConstruct
    void init() {
        if (masterPassword == null || masterPassword.isBlank()) {
            String envPw = System.getenv("ENCRYPTION_MASTER_KEY");
            if (envPw == null || envPw.isBlank()) {
                envPw = System.getenv("JASYPT_ENCRYPTOR_PASSWORD");
            }
            if (envPw != null && !envPw.isBlank()) {
                this.masterPassword = envPw;
            } else {
                if (isStrictProductionProfile()) {
                    throw new IllegalStateException(
                            "FATAL: app.security.encryption.master-password / ENCRYPTION_MASTER_KEY must be set in production");
                }
                // Default fallback for dev/test environments only
                this.masterPassword = "DevTestEncryptionKey-ChangeInProduction-32chars";
                log.warn("AesGcmEncryptionService: initialized with dev fallback master key");
            }
        }
    }

    private boolean isStrictProductionProfile() {
        if (environment == null) {
            return false;
        }
        String[] active = environment.getActiveProfiles();
        if (active.length == 0) {
            return false;
        }
        for (String p : active) {
            if ("dev".equalsIgnoreCase(p) || "test".equalsIgnoreCase(p)
                    || "local".equalsIgnoreCase(p) || "default".equalsIgnoreCase(p)) {
                return false;
            }
        }
        return true;
    }

    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            return plaintext;
        }
        try {
            byte[] salt = new byte[SALT_LENGTH];
            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(salt);
            secureRandom.nextBytes(iv);

            SecretKey key = deriveKey(masterPassword, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            byte[] combined = new byte[SALT_LENGTH + IV_LENGTH + ciphertext.length];
            System.arraycopy(salt, 0, combined, 0, SALT_LENGTH);
            System.arraycopy(iv, 0, combined, SALT_LENGTH, IV_LENGTH);
            System.arraycopy(ciphertext, 0, combined, SALT_LENGTH + IV_LENGTH, ciphertext.length);

            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new EncryptionException("AES-256-GCM encryption failed", e);
        }
    }

    public String decrypt(String base64Cipher) {
        if (base64Cipher == null || base64Cipher.isBlank()) {
            return base64Cipher;
        }
        try {
            byte[] combined = Base64.getDecoder().decode(base64Cipher);
            if (combined.length < SALT_LENGTH + IV_LENGTH + 1) {
                return base64Cipher; // not encrypted or corrupted
            }

            byte[] salt = new byte[SALT_LENGTH];
            byte[] iv = new byte[IV_LENGTH];
            byte[] ciphertext = new byte[combined.length - SALT_LENGTH - IV_LENGTH];
            System.arraycopy(combined, 0, salt, 0, SALT_LENGTH);
            System.arraycopy(combined, SALT_LENGTH, iv, 0, IV_LENGTH);
            System.arraycopy(combined, SALT_LENGTH + IV_LENGTH, ciphertext, 0, ciphertext.length);

            SecretKey key = deriveKey(masterPassword, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.error("AES-256-GCM decryption error: {}", e.getMessage());
            throw new EncryptionException("AES-256-GCM decryption failed", e);
        }
    }

    private static SecretKey deriveKey(String password, byte[] salt) throws Exception {
        KeySpec spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH);
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] keyBytes = factory.generateSecret(spec).getEncoded();
        return new SecretKeySpec(keyBytes, "AES");
    }
}
