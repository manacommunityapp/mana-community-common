package com.manacommunity.common.security;

import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keyring management for JWT cryptographic signing and verification keys.
 * Supports zero-downtime key rotation by preserving historical keys
 * identified by Key IDs ('kid') in the JWT header.
 */
@Slf4j
@Component
public class JwtKeyStore {

    public static final String DEFAULT_PRIMARY_KID = "k1";

    private final Map<String, SecretKey> keyring = new ConcurrentHashMap<>();
    private volatile String activeKeyId;

    public JwtKeyStore(
            @Value("${app.security.jwt.secret}") String primarySecret,
            @Value("${app.security.jwt.active-kid:" + DEFAULT_PRIMARY_KID + "}") String activeKid,
            @Value("${app.security.jwt.keys:#{null}}") String additionalKeys) {

        this.activeKeyId = (activeKid != null && !activeKid.isBlank()) ? activeKid.trim() : DEFAULT_PRIMARY_KID;

        // Register primary key
        if (primarySecret != null && !primarySecret.isBlank()) {
            registerKey(this.activeKeyId, primarySecret);
        }

        // Parse optional additional historical keys: "kid1:secret1,kid2:secret2"
        if (additionalKeys != null && !additionalKeys.isBlank()) {
            for (String pair : additionalKeys.split(",")) {
                String[] parts = pair.split(":", 2);
                if (parts.length == 2 && !parts[0].isBlank() && !parts[1].isBlank()) {
                    registerKey(parts[0].trim(), parts[1].trim());
                }
            }
        }

        log.info("JwtKeyStore initialized with {} key(s), active kid: {}", keyring.size(), this.activeKeyId);
    }

    /**
     * Registers a key in the keyring.
     */
    public synchronized void registerKey(String kid, String secret) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalArgumentException(
                    "JWT secret for kid [" + kid + "] must be at least 32 characters (256 bits) for HS256.");
        }
        SecretKey secretKey = Keys.hmacShaKeyFor(keyBytes);
        keyring.put(kid, secretKey);
        log.debug("Registered JWT key with kid: {}", kid);
    }

    /**
     * Rotates the active signing key to a new key ID.
     */
    public synchronized void rotateKey(String newKid, String newSecret) {
        registerKey(newKid, newSecret);
        this.activeKeyId = newKid;
        log.warn("Rotated active JWT signing key to kid: {}", newKid);
    }

    /**
     * Sets an existing key in the keyring as the active key.
     */
    public synchronized void setActiveKeyId(String kid) {
        if (!keyring.containsKey(kid)) {
            throw new IllegalArgumentException("Cannot activate unknown kid: " + kid);
        }
        this.activeKeyId = kid;
        log.warn("Switched active JWT signing key to existing kid: {}", kid);
    }

    public String getActiveKeyId() {
        return activeKeyId;
    }

    public SecretKey getActiveKey() {
        SecretKey key = keyring.get(activeKeyId);
        if (key == null) {
            throw new IllegalStateException("Active JWT signing key not found for kid: " + activeKeyId);
        }
        return key;
    }

    /**
     * Resolves key by kid. If kid is null or empty, falls back to active key (for legacy tokens).
     */
    public SecretKey getKey(String kid) {
        if (kid == null || kid.isBlank()) {
            return getActiveKey();
        }
        return keyring.get(kid);
    }

    public boolean hasKey(String kid) {
        return kid != null && keyring.containsKey(kid);
    }

    public Map<String, SecretKey> getKeyring() {
        return Collections.unmodifiableMap(keyring);
    }
}
