package com.manacommunity.common.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.*;

/**
 * Standard Multi-Factor Authentication (MFA) engine complying with RFC 6238 (TOTP).
 * Compatible with Google Authenticator, Microsoft Authenticator, 1Password, and Authy.
 */
@Slf4j
@Service
public class TotpMfaService {

    private static final String CRYPTO_ALGO = "HmacSHA1";
    private static final int TIME_STEP_SECONDS = 30;
    private static final int CODE_DIGITS = 6;
    private static final int SECRET_BYTE_LENGTH = 20; // 160 bits
    private static final int DEFAULT_TIME_DRIFT_WINDOWS = 1; // +/- 30 seconds

    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Generates a new random Base32 encoded TOTP secret key.
     */
    public String generateSecretKey() {
        byte[] buffer = new byte[SECRET_BYTE_LENGTH];
        secureRandom.nextBytes(buffer);
        return encodeBase32(buffer);
    }

    /**
     * Generates standard 'otpauth://' URI for QR code generation.
     */
    public String generateQrCodeUri(String accountEmail, String secret, String issuer) {
        String encodedIssuer = URLEncoder.encode(issuer, StandardCharsets.UTF_8);
        String encodedAccount = URLEncoder.encode(accountEmail, StandardCharsets.UTF_8);
        return String.format(
                "otpauth://totp/%s:%s?secret=%s&issuer=%s&algorithm=SHA1&digits=%d&period=%d",
                encodedIssuer, encodedAccount, secret, encodedIssuer, CODE_DIGITS, TIME_STEP_SECONDS
        );
    }

    /**
     * Verifies user-entered 6-digit TOTP code against secret.
     */
    public boolean verifyCode(String secret, String code) {
        return verifyCode(secret, code, DEFAULT_TIME_DRIFT_WINDOWS);
    }

    /**
     * Verifies TOTP code allowing +/- time drift steps.
     */
    public boolean verifyCode(String secret, String code, int windowSteps) {
        if (secret == null || code == null || code.trim().length() != CODE_DIGITS) {
            return false;
        }

        try {
            int codeInt = Integer.parseInt(code.trim());
            long currentTimestamp = System.currentTimeMillis() / 1000L;
            long currentStep = currentTimestamp / TIME_STEP_SECONDS;

            byte[] keyBytes = decodeBase32(secret);

            for (int i = -windowSteps; i <= windowSteps; i++) {
                int calculatedCode = generateTotpCode(keyBytes, currentStep + i);
                if (calculatedCode == codeInt) {
                    return true;
                }
            }
        } catch (Exception ex) {
            log.debug("TOTP verification error: {}", ex.getMessage());
        }
        return false;
    }

    /**
     * Generates a list of emergency one-time backup recovery codes.
     */
    public List<String> generateBackupCodes(int count) {
        List<String> codes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            byte[] bytes = new byte[4];
            secureRandom.nextBytes(bytes);
            String hex = HexFormat.of().formatHex(bytes).toUpperCase();
            codes.add(hex.substring(0, 4) + "-" + hex.substring(4));
        }
        return codes;
    }

    /**
     * Hashes backup code using SHA-256 for secure database storage.
     */
    public String hashBackupCode(String rawCode) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawCode.replace("-", "").trim().toUpperCase().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    public int generateCurrentCode(String secret) {
        long currentStep = (System.currentTimeMillis() / 1000L) / TIME_STEP_SECONDS;
        return generateTotpCode(decodeBase32(secret), currentStep);
    }

    private int generateTotpCode(byte[] key, long timeStep) {
        try {
            byte[] data = ByteBuffer.allocate(8).putLong(timeStep).array();
            Mac mac = Mac.getInstance(CRYPTO_ALGO);
            mac.init(new SecretKeySpec(key, CRYPTO_ALGO));
            byte[] hash = mac.doFinal(data);

            // Dynamic truncation (RFC 4226)
            int offset = hash[hash.length - 1] & 0xF;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);

            return binary % (int) Math.pow(10, CODE_DIGITS);
        } catch (Exception e) {
            throw new RuntimeException("Failed to calculate TOTP code", e);
        }
    }

    private String encodeBase32(byte[] data) {
        StringBuilder result = new StringBuilder();
        int buffer = 0;
        int next = 0;
        int bitsLeft = 0;
        while (next < data.length) {
            buffer <<= 8;
            buffer |= data[next++] & 0xFF;
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                int index = (buffer >> (bitsLeft - 5)) & 0x1F;
                bitsLeft -= 5;
                result.append(BASE32_ALPHABET.charAt(index));
            }
        }
        if (bitsLeft > 0) {
            int index = (buffer << (5 - bitsLeft)) & 0x1F;
            result.append(BASE32_ALPHABET.charAt(index));
        }
        return result.toString();
    }

    private byte[] decodeBase32(String base32) {
        String clean = base32.trim().toUpperCase().replace("=", "");
        byte[] bytes = new byte[clean.length() * 5 / 8];
        int buffer = 0;
        int bitsLeft = 0;
        int count = 0;
        for (char c : clean.toCharArray()) {
            int val = BASE32_ALPHABET.indexOf(c);
            if (val < 0) {
                throw new IllegalArgumentException("Invalid Base32 character: " + c);
            }
            buffer <<= 5;
            buffer |= val & 0x1F;
            bitsLeft += 5;
            while (bitsLeft >= 8) {
                bytes[count++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        return count == bytes.length ? bytes : Arrays.copyOf(bytes, count);
    }
}
