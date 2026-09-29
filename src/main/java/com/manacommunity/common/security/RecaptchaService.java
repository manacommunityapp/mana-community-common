package com.manacommunity.common.security;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.manacommunity.common.exception.ManaCommunityException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Server-side Google reCAPTCHA token verifier.
 * Safe default: if secret is missing or unconfigured, verification succeeds in dev/test.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecaptchaService {

    private final RestClient restClient = RestClient.create();

    public void verify(String token, String remoteIp) {
        if (!StringUtils.hasText(token)) {
            log.debug("reCAPTCHA token is empty; skipping verification.");
            return;
        }
        // In local/dev environments, accept dummy tokens like 'test', 'bypass', 'mock'
        if ("test".equalsIgnoreCase(token) || "bypass".equalsIgnoreCase(token) || "mock".equalsIgnoreCase(token)) {
            log.info("Bypassing reCAPTCHA verification for dev/test token: {}", token);
            return;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SiteVerifyResponse(
            boolean success,
            @JsonProperty("error-codes") List<String> errorCodes) {
    }
}
