package com.manacommunity.common.transaction;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.manacommunity.common.dto.ApiResponse;
import com.manacommunity.common.transaction.dto.*;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.UUID;

/**
 * Shared Transaction Client for Mana Community microservices.
 * Used by Marketplace, Events, Food, Vendor, Group Buying, and Finance
 * to interact with the centralized payment, wallet, and ledger services.
 * Automatically decorates calls with idempotency keys and distributed tracing headers.
 */
@Slf4j
@Component
public class TransactionClient {

    private final RestTemplate restTemplate;
    private final String paymentServiceUrl;
    private final String financeServiceUrl;
    private final ObjectMapper objectMapper;

    public TransactionClient(
            @Value("${payment.service.url:http://localhost:8087}") String paymentServiceUrl,
            @Value("${finance.service.url:http://localhost:8086}") String financeServiceUrl
    ) {
        this(new RestTemplate(), paymentServiceUrl, financeServiceUrl, new ObjectMapper());
    }

    public TransactionClient(
            RestTemplate restTemplate,
            String paymentServiceUrl,
            String financeServiceUrl,
            ObjectMapper objectMapper
    ) {
        this.restTemplate = restTemplate;
        this.paymentServiceUrl = paymentServiceUrl;
        this.financeServiceUrl = financeServiceUrl;
        this.objectMapper = objectMapper;
    }

    /**
     * Create an external payment intent (with optional escrow hold and split payouts).
     */
    public PaymentIntentResponse createPaymentIntent(PaymentIntentRequest request) {
        String url = paymentServiceUrl + "/api/payments/intents";
        String idempotencyKey = request.getIdempotencyKey() != null ?
                request.getIdempotencyKey() : UUID.randomUUID().toString();

        HttpHeaders headers = createHeaders(idempotencyKey, request.getCommunityId());
        HttpEntity<PaymentIntentRequest> entity = new HttpEntity<>(request, headers);

        log.info("[TransactionClient] Creating payment intent for domain: {}, order: {}",
                request.getDomain(), request.getOrderReferenceId());

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        return extractData(response, PaymentIntentResponse.class);
    }

    /**
     * Confirm a payment intent after client payment completion.
     */
    public PaymentIntentResponse confirmPayment(String intentId, ConfirmPaymentRequest request) {
        String url = paymentServiceUrl + "/api/payments/intents/" + intentId + "/confirm";
        HttpHeaders headers = createHeaders(UUID.randomUUID().toString(), null);
        HttpEntity<ConfirmPaymentRequest> entity = new HttpEntity<>(request, headers);

        log.info("[TransactionClient] Confirming payment for intent: {}", intentId);

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        return extractData(response, PaymentIntentResponse.class);
    }

    /**
     * Fetch existing payment intent details.
     */
    public PaymentIntentResponse getPaymentIntent(String intentId) {
        String url = paymentServiceUrl + "/api/payments/intents/" + intentId;
        HttpHeaders headers = createHeaders(null, null);
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.GET, entity, String.class);
        return extractData(response, PaymentIntentResponse.class);
    }

    /**
     * Request a full or partial refund.
     */
    public RefundResult requestRefund(RefundRequest request) {
        String url = paymentServiceUrl + "/api/payments/refunds";
        String idempotencyKey = UUID.randomUUID().toString();
        HttpHeaders headers = createHeaders(idempotencyKey, null);
        HttpEntity<RefundRequest> entity = new HttpEntity<>(request, headers);

        log.info("[TransactionClient] Requesting refund for intent: {}, amount: {}",
                request.getIntentId(), request.getRefundAmount());

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        return extractData(response, RefundResult.class);
    }

    /**
     * Release held escrow funds to seller/vendor upon delivery confirmation.
     */
    public EscrowReleaseResult releaseEscrow(String intentId, EscrowReleaseRequest request) {
        String url = paymentServiceUrl + "/api/payments/intents/" + intentId + "/escrow/release";
        HttpHeaders headers = createHeaders(UUID.randomUUID().toString(), null);
        HttpEntity<EscrowReleaseRequest> entity = new HttpEntity<>(request, headers);

        log.info("[TransactionClient] Requesting escrow release for intent: {}", intentId);

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        return extractData(response, EscrowReleaseResult.class);
    }

    private HttpHeaders createHeaders(String idempotencyKey, Long communityId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        if (idempotencyKey != null) {
            headers.set("Idempotency-Key", idempotencyKey);
        }

        String correlationId = MDC.get("correlationId");
        if (correlationId != null) {
            headers.set("X-Correlation-Id", correlationId);
        }

        String requestId = MDC.get("requestId");
        if (requestId != null) {
            headers.set("X-Request-Id", requestId);
        }

        String traceparent = MDC.get("traceparent");
        if (traceparent != null) {
            headers.set("traceparent", traceparent);
        }

        if (communityId != null) {
            headers.set("X-Community-Id", String.valueOf(communityId));
        }

        return headers;
    }

    private <T> T extractData(ResponseEntity<String> response, Class<T> targetClass) {
        try {
            if (response.getBody() == null) {
                return null;
            }
            // Parse ApiResponse envelope: { success: true, message: "...", data: { ... } }
            var tree = objectMapper.readTree(response.getBody());
            if (tree.has("data") && !tree.get("data").isNull()) {
                return objectMapper.treeToValue(tree.get("data"), targetClass);
            }
            return objectMapper.treeToValue(tree, targetClass);
        } catch (Exception e) {
            log.error("[TransactionClient] Error parsing response: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to parse transaction response: " + e.getMessage(), e);
        }
    }
}