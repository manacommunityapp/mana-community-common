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

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/**
 * OpenID Connect (OIDC) identity token validation and claims resolution.
 * Supports Google, Apple, Microsoft, and standard OAuth2/OIDC providers.
 */
@Slf4j
@Service
public class OidcService {

    private final ObjectMapper objectMapper;
    private final Set<String> trustedIssuers = new HashSet<>();
    private final String expectedAudience;

    public OidcService(
            ObjectMapper objectMapper,
            @Value("${app.security.oidc.trusted-issuers:https://accounts.google.com,https://appleid.apple.com}") String trustedIssuersConfig,
            @Value("${app.security.oidc.client-id:mana-community-web}") String expectedAudience) {
        this.objectMapper = objectMapper;
        this.expectedAudience = expectedAudience;
        if (trustedIssuersConfig != null) {
            for (String iss : trustedIssuersConfig.split(",")) {
                this.trustedIssuers.add(iss.trim());
            }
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
        if (parts.length < 2) {
            throw new IllegalArgumentException("Invalid OIDC JWT format");
        }

        try {
            byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[1]);
            JsonNode claims = objectMapper.readTree(new String(payloadBytes, StandardCharsets.UTF_8));

            String issuer = claims.has("iss") ? claims.get("iss").asText() : null;
            if (issuer == null || !isTrustedIssuer(issuer)) {
                throw new SecurityException("Untrusted or invalid OIDC token issuer: " + issuer);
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
                    log.warn("OIDC token aud [{}] does not match configured audience [{}]", audNode, expectedAudience);
                }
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
}
