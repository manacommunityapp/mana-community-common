package com.manacommunity.common.security;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.manacommunity.common.exception.ManaCommunityException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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
 * Config-gated via {@code app.security.recaptcha.enabled}: fails closed when enabled.
 */
@Slf4j
@Service
public class RecaptchaService {

    private final RestClient restClient = RestClient.create();

    @Value("${app.security.recaptcha.enabled:false}")
    private boolean enabled;

    @Value("${app.security.recaptcha.secret:}")
    private String secret;

    @Value("${app.security.recaptcha.verify-url:https://www.google.com/recaptcha/api/siteverify}")
    private String verifyUrl;

    @Autowired
    public RecaptchaService() {
    }

    public RecaptchaService(boolean enabled, String secret, String verifyUrl) {
        this.enabled = enabled;
        this.secret = secret;
        this.verifyUrl = verifyUrl;
    }

    public void verify(String token, String remoteIp) {
        if (!enabled) {
            return;
        }
        if (!StringUtils.hasText(secret)) {
            log.error("reCAPTCHA is enabled but app.security.recaptcha.secret is missing");
            throw new ManaCommunityException(
                    "Captcha verification is misconfigured.", HttpStatus.INTERNAL_SERVER_ERROR, "RECAPTCHA_MISCONFIGURED");
        }
        if (!StringUtils.hasText(token)) {
            throw new ManaCommunityException(
                    "Captcha verification is required.", HttpStatus.BAD_REQUEST, "RECAPTCHA_MISSING");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secret", secret);
        form.add("response", token);
        if (StringUtils.hasText(remoteIp)) {
            form.add("remoteip", remoteIp);
        }

        try {
            SiteVerifyResponse body = restClient.post()
                    .uri(verifyUrl)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(SiteVerifyResponse.class);
            if (body == null || !body.success()) {
                log.warn("reCAPTCHA verification failed: {}", body == null ? "null" : body.errorCodes());
                throw new ManaCommunityException(
                        "Captcha verification failed.", HttpStatus.BAD_REQUEST, "RECAPTCHA_FAILED");
            }
        } catch (ManaCommunityException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("reCAPTCHA siteverify call errored: {}", ex.getMessage());
            throw new ManaCommunityException(
                    "Could not verify captcha.", HttpStatus.BAD_GATEWAY, "RECAPTCHA_UNAVAILABLE");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SiteVerifyResponse(
            boolean success,
            @JsonProperty("error-codes") List<String> errorCodes) {
    }
}
