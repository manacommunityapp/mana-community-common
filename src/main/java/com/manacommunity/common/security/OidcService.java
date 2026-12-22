package com.manacommunity.common.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * OpenID Connect (OIDC) identity token validation and claims resolution.
 * Supports Google, Apple, Microsoft, and standard OAuth2/OIDC providers with JWKS signature verification.
 */
@Slf4j
@Service
public class OidcService {

    private final ObjectMapper objectMapper;
    private final Set<String> trustedIssuers = new HashSet<>();
    private final String expectedAudience;
    private final boolean verifySignatures;
    private final HttpClient httpClient;
    private final Map<String, PublicKey> keyCache = new ConcurrentHashMap<>();
    private volatile long keyCacheExpiresAt = 0L;

    public OidcService(
            ObjectMapper objectMapper,
            String trustedIssuersConfig,
            String expectedAudience) {
        this(objectMapper, trustedIssuersConfig, expectedAudience, false);
    }

    @Autowired
    public OidcService(
            ObjectMapper objectMapper,
            @Value("${app.security.oidc.trusted-issuers:https://accounts.google.com,https://appleid.apple.com}") String trustedIssuersConfig,
            @Value("${app.security.oidc.client-id:mana-community-web}") String expectedAudience,
            @Value("${app.security.oidc.verify-signatures:true}") boolean verifySignatures) {
        this.objectMapper = objectMapper;
        this.expectedAudience = expectedAudience;
        this.verifySignatures = verifySignatures;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        if (trustedIssuersConfig != null) {
            for (String iss : trustedIssuersConfig.split(",")) {
                if (!iss.isBlank()) {
                    this.trustedIssuers.add(iss.trim());
                }
            }
        }
    }

    /** Registers a trusted public key (useful for rotated/offline/test JWKS keys). */
    public void registerPublicKey(String kid, PublicKey publicKey) {
        if (kid != null && publicKey != null) {
            keyCache.put(kid, publicKey);
            keyCacheExpiresAt = Math.max(keyCacheExpiresAt, System.currentTimeMillis() + 300_000L);
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OidcUserProfile {
        private String subject;
        private String email;
        private boolean emailVerified;
        private String name;
        private String givenName;
        private String familyName;
        private String picture;
        private String issuer;
    }

    /**
     * Validates and parses an unencrypted OIDC ID token structure.
     */
    public OidcUserProfile validateAndExtractProfile(String idToken) {
        if (idToken == null || idToken.isBlank()) {
            throw new IllegalArgumentException("OIDC ID token is required");
        }

        String[] parts = idToken.split("\\.");
        if (parts.length < 2 || (verifySignatures && parts.length != 3)) {
            throw new IllegalArgumentException("Invalid OIDC JWT format");
        }

        try {
            byte[] headerBytes = Base64.getUrlDecoder().decode(parts[0]);
            JsonNode header = objectMapper.readTree(new String(headerBytes, StandardCharsets.UTF_8));
            byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[1]);
            JsonNode claims = objectMapper.readTree(new String(payloadBytes, StandardCharsets.UTF_8));

            String issuer = claims.has("iss") ? claims.get("iss").asText() : null;
            if (issuer == null || !isTrustedIssuer(issuer)) {
                throw new SecurityException("Untrusted or invalid OIDC token issuer: " + issuer);
            }

            if (verifySignatures) {
                verifyJwtSignature(parts, header, issuer);
            }

            if (claims.has("exp")) {
                long expSeconds = claims.get("exp").asLong();
                if (Instant.ofEpochSecond(expSeconds).isBefore(Instant.now())) {
                    throw new SecurityException("OIDC token has expired");
                }
            }

            if (claims.has("aud")) {
                JsonNode audNode = claims.get("aud");
                boolean matchesAud = false;
                if (audNode.isArray()) {
                    for (JsonNode a : audNode) {
                        if (expectedAudience.equalsIgnoreCase(a.asText())) {
                            matchesAud = true;
                            break;
                        }
                    }
                } else if (expectedAudience.equalsIgnoreCase(audNode.asText())) {
                    matchesAud = true;
                }
                if (!matchesAud && !"*".equals(expectedAudience)) {
                    if (verifySignatures) {
                        throw new SecurityException("OIDC token audience mismatch");
                    }
                    log.warn("OIDC token aud [{}] does not match configured audience [{}]", audNode, expectedAudience);
                }
            } else if (verifySignatures && !"*".equals(expectedAudience)) {
                throw new SecurityException("OIDC token missing aud claim");
            }

            String subject = claims.has("sub") ? claims.get("sub").asText() : null;
            String email = claims.has("email") ? claims.get("email").asText() : null;
            boolean emailVerified = claims.has("email_verified") && claims.get("email_verified").asBoolean();
            String name = claims.has("name") ? claims.get("name").asText() : null;
            String picture = claims.has("picture") ? claims.get("picture").asText() : null;

            return OidcUserProfile.builder()
                    .subject(subject)
                    .email(email)
                    .emailVerified(emailVerified)
                    .name(name)
                    .picture(picture)
                    .issuer(issuer)
                    .build();

        } catch (SecurityException | IllegalArgumentException e) {
            throw e;
        } catch (Exception ex) {
            log.error("Failed to parse OIDC token claims", ex);
            throw new SecurityException("Failed to decode OIDC token", ex);
        }
    }

    private boolean isTrustedIssuer(String issuer) {
        if (trustedIssuers.isEmpty() || trustedIssuers.contains("*")) {
            return true;
        }
        for (String trusted : trustedIssuers) {
            if (issuer.equalsIgnoreCase(trusted) || issuer.startsWith(trusted)) {
                return true;
            }
        }
        return false;
    }

    private void verifyJwtSignature(String[] parts, JsonNode header, String issuer) throws Exception {
        String alg = header.has("alg") ? header.get("alg").asText() : "";
        String kid = header.has("kid") ? header.get("kid").asText() : null;
        if ("none".equalsIgnoreCase(alg) || alg.isBlank() || kid == null || kid.isBlank()) {
            throw new SecurityException("OIDC token missing signature algorithm or key id");
        }
        PublicKey key = resolvePublicKey(issuer, kid);
        if (key == null) {
            throw new SecurityException("No matching OIDC JWKS public key for kid: " + kid);
        }

        String jcaAlg = switch (alg) {
            case "RS256" -> "SHA256withRSA";
            case "RS384" -> "SHA384withRSA";
            case "RS512" -> "SHA512withRSA";
            case "ES256" -> "SHA256withECDSA";
            default -> throw new SecurityException("Unsupported OIDC JWS algorithm: " + alg);
        };

        Signature verifier = Signature.getInstance(jcaAlg);
        verifier.initVerify(key);
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        byte[] sigBytes = Base64.getUrlDecoder().decode(parts[2]);
        if (!verifier.verify(sigBytes)) {
            throw new SecurityException("Invalid OIDC token signature");
        }
    }

    private PublicKey resolvePublicKey(String issuer, String kid) throws Exception {
        PublicKey cached = keyCache.get(kid);
        if (cached != null && System.currentTimeMillis() < keyCacheExpiresAt) {
            return cached;
        }
        String jwksUrl = resolveJwksUri(issuer);
        HttpRequest req = HttpRequest.newBuilder(URI.create(jwksUrl))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new SecurityException("Failed to fetch OIDC JWKS: HTTP " + resp.statusCode());
        }
        JsonNode root = objectMapper.readTree(resp.body());
        JsonNode keys = root.get("keys");
        if (keys != null && keys.isArray()) {
            for (JsonNode k : keys) {
                String kId = k.has("kid") ? k.get("kid").asText() : null;
                PublicKey pk = parseJwk(k);
                if (kId != null && pk != null) {
                    keyCache.put(kId, pk);
                }
            }
            keyCacheExpiresAt = System.currentTimeMillis() + 300_000L;
        }
        return keyCache.get(kid);
    }

    private String resolveJwksUri(String issuer) throws Exception {
        if (issuer.startsWith("https://accounts.google.com")) {
            return "https://www.googleapis.com/oauth2/v3/certs";
        }
        if (issuer.startsWith("https://appleid.apple.com")) {
            return "https://appleid.apple.com/auth/keys";
        }
        String discovery = (issuer.endsWith("/") ? issuer : issuer + "/") + ".well-known/openid-configuration";
        HttpRequest req = HttpRequest.newBuilder(URI.create(discovery))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
            JsonNode doc = objectMapper.readTree(resp.body());
            if (doc.has("jwks_uri")) {
                return doc.get("jwks_uri").asText();
            }
        }
        throw new SecurityException("Unable to resolve JWKS URI for issuer: " + issuer);
    }

    private PublicKey parseJwk(JsonNode jwk) throws Exception {
        String kty = jwk.has("kty") ? jwk.get("kty").asText() : "";
        if ("RSA".equalsIgnoreCase(kty)) {
            BigInteger n = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.get("n").asText()));
            BigInteger e = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.get("e").asText()));
            return KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(n, e));
        }
        if ("EC".equalsIgnoreCase(kty)) {
            BigInteger x = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.get("x").asText()));
            BigInteger y = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.get("y").asText()));
            AlgorithmParameters params = AlgorithmParameters.getInstance("EC");
            params.init(new ECGenParameterSpec("secp256r1"));
            ECParameterSpec spec = params.getParameterSpec(ECParameterSpec.class);
            return KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(x, y), spec));
        }
        return null;
    }
}
