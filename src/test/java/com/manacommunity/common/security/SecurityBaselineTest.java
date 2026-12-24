package com.manacommunity.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.manacommunity.common.user.model.AppUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class SecurityBaselineTest {

    private static final String SECRET_V1 = "my-super-secret-key-that-is-at-least-32-chars-long-123";
    private static final String SECRET_V2 = "another-brand-new-rotated-super-secret-key-32-chars-456";

    @Test
    @DisplayName("1. JWT Key Rotation: Mint with V1, rotate to V2, verify both keys validate seamlessly")
    void testJwtKeyRotation() {
        JwtKeyStore keyStore = new JwtKeyStore(SECRET_V1, "k1", null);
        JwtTokenProvider provider = new JwtTokenProvider(keyStore, 900000, 604800000, "mana-community");

        AppUser user = AppUser.builder()
                .id(101L)
                .email("sandeep@example.com")
                .role("ADMIN")
                .build();

        // 1. Generate token with active key k1
        String tokenV1 = provider.generateToken(user);
        assertNotNull(tokenV1);
        assertTrue(provider.validateToken(tokenV1));
        assertEquals("sandeep@example.com", provider.getEmail(tokenV1));
        assertEquals(101L, provider.getUserId(tokenV1));

        // 2. Rotate to new key k2
        keyStore.rotateKey("k2", SECRET_V2);
        assertEquals("k2", keyStore.getActiveKeyId());

        // 3. New token signed with k2
        String tokenV2 = provider.generateToken(user);
        assertNotNull(tokenV2);
        assertTrue(provider.validateToken(tokenV2));

        // 4. Token minted with k1 STILL validates because k1 is retained in keyring!
        assertTrue(provider.validateToken(tokenV1));
        assertEquals("sandeep@example.com", provider.getEmail(tokenV1));
    }

    @Test
    @DisplayName("2. Multi-Factor Authentication: RFC 6238 TOTP generation, verification, and backup codes")
    void testTotpMfaLifecycle() {
        TotpMfaService mfaService = new TotpMfaService();

        // Generate secret
        String secret = mfaService.generateSecretKey();
        assertNotNull(secret);
        assertTrue(secret.length() >= 16);

        // Generate QR URI
        String qrUri = mfaService.generateQrCodeUri("user@manacommunity.com", secret, "ManaCommunity");
        assertTrue(qrUri.startsWith("otpauth://totp/ManaCommunity:user%40manacommunity.com"));
        assertTrue(qrUri.contains("secret=" + secret));

        // Compute current 6-digit code
        int currentCode = mfaService.generateCurrentCode(secret);
        String codeStr = String.format("%06d", currentCode);

        // Verify valid code
        assertTrue(mfaService.verifyCode(secret, codeStr));

        // Verify invalid code fails
        assertFalse(mfaService.verifyCode(secret, "000000".equals(codeStr) ? "999999" : "000000"));

        // Generate and verify backup codes
        List<String> backupCodes = mfaService.generateBackupCodes(8);
        assertEquals(8, backupCodes.size());
        for (String code : backupCodes) {
            assertTrue(code.matches("^[A-F0-9]{4}-[A-F0-9]{4}$"));
            String hashed = mfaService.hashBackupCode(code);
            assertNotNull(hashed);
            assertEquals(64, hashed.length()); // SHA-256 hex string
        }
    }

    @Test
    @DisplayName("3. Idempotency Engine: Atomic lock acquisition, conflict detection, and cached replay")
    void testIdempotencyEngine() {
        IdempotencyService idempotencyService = new IdempotencyService();
        String idempotencyKey = "req-uuid-999-aaa";

        // First attempt acquires lock
        assertTrue(idempotencyService.tryAcquire(idempotencyKey));

        // Concurrent attempt while PROCESSING fails
        assertFalse(idempotencyService.tryAcquire(idempotencyKey));

        IdempotencyService.CachedResponse inFlight = idempotencyService.get(idempotencyKey);
        assertEquals(IdempotencyService.ExecutionState.PROCESSING, inFlight.getState());

        // Complete operation with status 201 and payload
        byte[] responseBody = "{\"id\":42,\"status\":\"CREATED\"}".getBytes();
        idempotencyService.complete(idempotencyKey, 201, "application/json", responseBody);

        // Subsequent lookup returns cached response
        IdempotencyService.CachedResponse completed = idempotencyService.get(idempotencyKey);
        assertEquals(IdempotencyService.ExecutionState.COMPLETED, completed.getState());
        assertEquals(201, completed.getStatus());
        assertEquals("application/json", completed.getContentType());
        assertArrayEquals(responseBody, completed.getBody());
    }

    @Test
    @DisplayName("4. AES-256-GCM Field-Level Encryption: Roundtrip confidentiality and authentication")
    void testFieldLevelEncryption() {
        AesGcmEncryptionService encryptionService = new AesGcmEncryptionService("TestMasterSecretKeyForAES256GCM!!");
        encryptionService.init();

        String sensitivePan = "ABCDE1234F";
        String sensitiveAadhaar = "998877665544";

        String cipherPan = encryptionService.encrypt(sensitivePan);
        String cipherAadhaar = encryptionService.encrypt(sensitiveAadhaar);

        assertNotEquals(sensitivePan, cipherPan);
        assertNotEquals(sensitiveAadhaar, cipherAadhaar);

        assertEquals(sensitivePan, encryptionService.decrypt(cipherPan));
        assertEquals(sensitiveAadhaar, encryptionService.decrypt(cipherAadhaar));
    }

    @Test
    @DisplayName("5. Secrets Manager: Fail-fast detection on insecure default secrets in production")
    void testSecretsManagerFailFast() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        prodEnv.setProperty("app.security.jwt.secret", "dev-only-insecure-secret-default-string");

        SecretsManagerService prodSecretsManager = new SecretsManagerService(prodEnv);
        IllegalStateException ex = assertThrows(IllegalStateException.class, prodSecretsManager::validateSecretsOnStartup);
        assertTrue(ex.getMessage().contains("CRITICAL SECURITY VIOLATION"));

        // Allowed in test profile
        MockEnvironment testEnv = new MockEnvironment();
        testEnv.setActiveProfiles("test");
        testEnv.setProperty("app.security.jwt.secret", "dev-only-insecure-secret-default-string");

        SecretsManagerService testSecretsManager = new SecretsManagerService(testEnv);
        assertDoesNotThrow(testSecretsManager::validateSecretsOnStartup);
    }

    @Test
    @DisplayName("6. OIDC Service: Validates ID token payload and extracts user profile")
    void testOidcProfileExtraction() {
        ObjectMapper mapper = new ObjectMapper();
        OidcService oidcService = new OidcService(mapper, "https://accounts.google.com", "mana-community-web");

        // Construct sample mock OIDC payload
        long exp = (System.currentTimeMillis() / 1000L) + 3600;
        String payloadJson = "{"
                + "\"iss\":\"https://accounts.google.com\","
                + "\"aud\":\"mana-community-web\","
                + "\"sub\":\"google-uid-12345\","
                + "\"email\":\"resident@gmail.com\","
                + "\"email_verified\":true,"
                + "\"name\":\"Rahul Sharma\","
                + "\"exp\":" + exp
                + "}";

        String header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes());
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(payloadJson.getBytes());
        String signature = Base64.getUrlEncoder().withoutPadding().encodeToString("dummy-signature".getBytes());
        String idToken = header + "." + payload + "." + signature;

        OidcService.OidcUserProfile profile = oidcService.validateAndExtractProfile(idToken);
        assertNotNull(profile);
        assertEquals("google-uid-12345", profile.getSubject());
        assertEquals("resident@gmail.com", profile.getEmail());
        assertTrue(profile.isEmailVerified());
        assertEquals("Rahul Sharma", profile.getName());
    }

    @Test
    @DisplayName("7. OIDC Service (Strict): Verifies RS256 signatures and rejects forged tokens")
    void testOidcStrictSignatureVerification() throws Exception {
        java.security.KeyPairGenerator kpg = java.security.KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        java.security.KeyPair keyPair = kpg.generateKeyPair();

        ObjectMapper mapper = new ObjectMapper();
        OidcService strictOidc = new OidcService(mapper, "https://accounts.google.com", "mana-community-web", true);
        strictOidc.registerPublicKey("test-kid-1", keyPair.getPublic());

        long exp = (System.currentTimeMillis() / 1000L) + 3600;
        String payloadJson = "{\"iss\":\"https://accounts.google.com\",\"aud\":\"mana-community-web\",\"sub\":\"oidc-sub-1\",\"email\":\"verified@gmail.com\",\"email_verified\":true,\"exp\":" + exp + "}";
        String headerJson = "{\"alg\":\"RS256\",\"kid\":\"test-kid-1\",\"typ\":\"JWT\"}";
        String headerB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(headerJson.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String payloadB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(payloadJson.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        java.security.Signature signer = java.security.Signature.getInstance("SHA256withRSA");
        signer.initSign(keyPair.getPrivate());
        signer.update((headerB64 + "." + payloadB64).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        String sigB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign());

        OidcService.OidcUserProfile profile = strictOidc.validateAndExtractProfile(headerB64 + "." + payloadB64 + "." + sigB64);
        assertEquals("verified@gmail.com", profile.getEmail());

        String forgedSig = Base64.getUrlEncoder().withoutPadding().encodeToString("forged".getBytes());
        assertThrows(SecurityException.class,
                () -> strictOidc.validateAndExtractProfile(headerB64 + "." + payloadB64 + "." + forgedSig));
    }

    @Test
    @DisplayName("8. Recaptcha Service: Fails closed when enabled and token is missing")
    void testRecaptchaFailsClosedWhenEnabled() {
        RecaptchaService recaptcha = new RecaptchaService(true, "prod-secret", "https://www.google.com/recaptcha/api/siteverify");
        assertThrows(com.manacommunity.common.exception.ManaCommunityException.class,
                () -> recaptcha.verify("", "127.0.0.1"));
    }

    @Test
    @DisplayName("9. JWT Audience Validation: Mints configured audience and rejects wrong audience")
    void testJwtAudienceValidation() {
        JwtKeyStore keyStore = new JwtKeyStore(SECRET_V1, "k1", null);
        JwtTokenProvider apiProvider = new JwtTokenProvider(keyStore, 900000, 604800000, "mana-community", "mana-api");
        JwtTokenProvider otherProvider = new JwtTokenProvider(keyStore, 900000, 604800000, "mana-community", "other-api");

        AppUser user = AppUser.builder().id(101L).email("sandeep@example.com").role("ADMIN").build();
        String apiToken = apiProvider.generateToken(user);
        String otherToken = otherProvider.generateToken(user);

        assertTrue(apiProvider.validateToken(apiToken));
        assertFalse(apiProvider.validateToken(otherToken));
    }
}
