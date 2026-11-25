package com.manacommunity.common.transaction;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.manacommunity.common.transaction.dto.*;
import com.manacommunity.common.transaction.enums.EscrowReleaseCondition;
import com.manacommunity.common.transaction.enums.TransactionDomain;
import com.manacommunity.common.transaction.enums.TransactionIntentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionClientTest {

    @Mock
    private RestTemplate restTemplate;

    private TransactionClient transactionClient;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        transactionClient = new TransactionClient(
                restTemplate,
                "http://localhost:8087",
                "http://localhost:8086",
                objectMapper
        );
    }

    @Test
    @DisplayName("createPaymentIntent sends request with Idempotency-Key and parses response")
    void testCreatePaymentIntent() {
        PaymentIntentRequest request = PaymentIntentRequest.builder()
                .idempotencyKey("IDEMP_TEST_12345")
                .domain(TransactionDomain.MARKETPLACE)
                .orderReferenceId("ORD_998877")
                .communityId(101L)
                .payerId(55L)
                .amount(new BigDecimal("1200.00"))
                .holdInEscrow(true)
                .escrowReleaseCondition(EscrowReleaseCondition.ON_SERVICE_OTP)
                .build();

        String jsonResponse = """
            {
              "success": true,
              "message": "Payment intent created",
              "data": {
                "intentId": "PI_TEST_998877",
                "domain": "MARKETPLACE",
                "orderReferenceId": "ORD_998877",
                "amount": 1200.00,
                "status": "INITIATED",
                "escrowHeld": true
              }
            }
            """;

        when(restTemplate.exchange(
                eq("http://localhost:8087/api/payments/intents"),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        )).thenReturn(ResponseEntity.ok(jsonResponse));

        PaymentIntentResponse response = transactionClient.createPaymentIntent(request);

        assertThat(response).isNotNull();
        assertThat(response.getIntentId()).isEqualTo("PI_TEST_998877");
        assertThat(response.getDomain()).isEqualTo(TransactionDomain.MARKETPLACE);
        assertThat(response.isEscrowHeld()).isTrue();

        ArgumentCaptor<HttpEntity> captor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).exchange(anyString(), any(), captor.capture(), eq(String.class));
        assertThat(captor.getValue().getHeaders().getFirst("Idempotency-Key")).isEqualTo("IDEMP_TEST_12345");
        assertThat(captor.getValue().getHeaders().getFirst("X-Community-Id")).isEqualTo("101");
    }

    @Test
    @DisplayName("requestRefund sends refund request and parses RefundResult")
    void testRequestRefund() {
        RefundRequest request = RefundRequest.builder()
                .intentId("PI_TEST_998877")
                .refundAmount(new BigDecimal("300.00"))
                .reason("Damaged item")
                .build();

        String jsonResponse = """
            {
              "success": true,
              "message": "Refund processed",
              "data": {
                "refundId": "REF_123456",
                "intentId": "PI_TEST_998877",
                "amountRefunded": 300.00,
                "status": "REFUNDED"
              }
            }
            """;

        when(restTemplate.exchange(
                eq("http://localhost:8087/api/payments/refunds"),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        )).thenReturn(ResponseEntity.ok(jsonResponse));

        RefundResult result = transactionClient.requestRefund(request);

        assertThat(result).isNotNull();
        assertThat(result.getRefundId()).isEqualTo("REF_123456");
        assertThat(result.getAmountRefunded()).isEqualByComparingTo("300.00");
    }

    @Test
    @DisplayName("releaseEscrow dispatches release request and parses EscrowReleaseResult")
    void testReleaseEscrow() {
        EscrowReleaseRequest request = EscrowReleaseRequest.builder()
                .intentId("PI_TEST_998877")
                .verificationCode("987654")
                .verifiedBy("COURIER_AGENT_7")
                .build();

        String jsonResponse = """
            {
              "success": true,
              "message": "Escrow released",
              "data": {
                "intentId": "PI_TEST_998877",
                "releaseCondition": "ON_SERVICE_OTP",
                "status": "SETTLED",
                "settledSplitsCount": 2,
                "message": "Funds disbursed to vendor"
              }
            }
            """;

        when(restTemplate.exchange(
                eq("http://localhost:8087/api/payments/intents/PI_TEST_998877/escrow/release"),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        )).thenReturn(ResponseEntity.ok(jsonResponse));

        EscrowReleaseResult result = transactionClient.releaseEscrow("PI_TEST_998877", request);

        assertThat(result).isNotNull();
        assertThat(result.getIntentId()).isEqualTo("PI_TEST_998877");
        assertThat(result.getStatus()).isEqualTo(TransactionIntentStatus.SETTLED);
        assertThat(result.getSettledSplitsCount()).isEqualTo(2);
    }
}