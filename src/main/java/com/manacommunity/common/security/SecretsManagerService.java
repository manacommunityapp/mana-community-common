package com.manacommunity.common.security;

import com.manacommunity.common.util.MaskingUtil;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Enterprise Secrets Management & Validation Baseline.
 *
 * <p>Features:
 * <ul>
 *   <li>Unified resolution across Environment variables, Cloud KMS/Vault, and System properties.</li>
 *   <li>Strict startup fail-fast validation forbidding insecure defaults in production environments.</li>
 *   <li>Zero cleartext leakage: provides masked outputs for diagnostics and audit trails.</li>
 * </ul>
 */
@Slf4j
@Service
public class SecretsManagerService {

    private static final Set<String> INSECURE_PATTERNS = Set.of(
            "dev-only-insecure-secret",
            "password",
            "changeme",
            "admin123",
            "123456",
            "secret",
            "root",
            "default"
    );

    private final Environment environment;

    @Value("${app.security.enforce-production-secrets:false}")
    private boolean enforceProductionSecrets;

    public SecretsManagerService(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    public void validateSecretsOnStartup() {
        boolean isDevOrTest = isDevOrTestProfile();
        log.info("SecretsManagerService: validating platform secrets (isDevOrTest={})", isDevOrTest);

        String jwtSecret = getSecret("app.security.jwt.secret", "JWT_SECRET");
        if (jwtSecret != null) {
            checkInsecureDefault("app.security.jwt.secret", jwtSecret, isDevOrTest);
        }

        String dbPassword = getSecret("spring.datasource.password", "DB_PASSWORD");
        if (dbPassword != null) {
            checkInsecureDefault("spring.datasource.password", dbPassword, isDevOrTest);
        }

        String masterEncryptionPassword = getSecret("jasypt.encryptor.password", "JASYPT_ENCRYPTOR_PASSWORD");
        if (masterEncryptionPassword != null) {
            checkInsecureDefault("jasypt.encryptor.password", masterEncryptionPassword, isDevOrTest);
        }
    }

    /**
     * Resolves a secret by config key or environment variable fallback.
     */
    public String getSecret(String propertyKey, String envKey) {
        if (envKey != null) {
            String envVal = System.getenv(envKey);
            if (envVal != null && !envVal.isBlank()) {
                return envVal;
            }
        }
        if (propertyKey != null) {
            String propVal = environment.getProperty(propertyKey);
            if (propVal != null && !propVal.isBlank()) {
                return propVal;
            }
        }
        return null;
    }

    /**
     * Resolves secret and returns safely masked representation for logs/diagnostics.
     */
    public String getMaskedSecret(String propertyKey, String envKey) {
        String secret = getSecret(propertyKey, envKey);
        if (secret == null) {
            return "[NOT_SET]";
        }
        return MaskingUtil.maskToken(secret);
    }

    public boolean isDevOrTestProfile() {
        if (enforceProductionSecrets) {
            return false;
        }
        String[] activeProfiles = environment.getActiveProfiles();
        if (activeProfiles == null || activeProfiles.length == 0) {
            return true; // default profile considered dev
        }
        for (String profile : activeProfiles) {
            String lower = profile.toLowerCase();
            if (lower.contains("prod") || lower.contains("stage") || lower.contains("live")) {
                return false;
            }
            if (lower.contains("test") || lower.contains("dev") || lower.contains("local")) {
                return true;
            }
        }
        return false;
    }

    private void checkInsecureDefault(String secretName, String value, boolean isDevOrTest) {
        String lower = value.toLowerCase().trim();
        for (String bad : INSECURE_PATTERNS) {
            if (lower.startsWith(bad) || lower.equals(bad)) {
                String errorMsg = String.format(
                        "CRITICAL SECURITY VIOLATION: Secret '%s' contains known insecure default '%s'. " +
                        "A cryptographically strong, random secret must be configured via environment variable.",
                        secretName, bad);
                if (!isDevOrTest || enforceProductionSecrets) {
                    log.error(errorMsg);
                    throw new IllegalStateException(errorMsg);
                } else {
                    log.warn("DEV/TEST WARNING: Secret '{}' uses insecure default value. Allowed ONLY in local/test.", secretName);
                }
                break;
            }
        }
    }
}
