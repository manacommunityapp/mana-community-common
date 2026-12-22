package com.manacommunity.common.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.manacommunity.common.event.DomainEventMessage;
import com.manacommunity.common.notification.NotificationClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DomainEventOutboxTest {

    @Mock DomainEventOutboxRepository outboxRepository;
    @Mock RestTemplate restTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void enqueueCapturesMdcCorrelationAndPersistsPendingRecord() {
        DomainEventOutboxService service = new DomainEventOutboxService(outboxRepository, objectMapper);
        when(outboxRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        MDC.put("correlationId", "corr-12345");
        try {
            DomainEventMessage event = DomainEventMessage.create(
                    "MARKETPLACE_ORDER_STATUS_CHANGED",
                    10L,
                    200L,
                    "MARKET_ORDER",
                    "99",
                    "Order updated",
                    "Order ORD-99 is now DELIVERED",
                    "mana-community-marketplace"
            );
            DomainEventOutboxEntity saved = service.enqueue(event);

            assertThat(saved.getStatus()).isEqualTo(OutboxStatus.PENDING);
            assertThat(saved.getCommunityId()).isEqualTo(10L);
            assertThat(saved.getTargetUserId()).isEqualTo(200L);
            assertThat(saved.getCorrelationId()).isEqualTo("corr-12345");
            assertThat(saved.getPayloadJson()).contains("MARKETPLACE_ORDER_STATUS_CHANGED");
        } finally {
            MDC.clear();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void notificationClientSendsInternalServiceKeyAndCorrelationHeaders() {
        NotificationClient client = new NotificationClient(restTemplate, "http://notification:8093", "svc-secret-key");
        when(restTemplate.postForEntity(anyString(), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(new ResponseEntity<>(Map.of("accepted", true), HttpStatus.ACCEPTED));

        DomainEventMessage msg = DomainEventMessage.create(
                "MARKETPLACE_ORDER_STATUS_CHANGED", 1L, 2L, "MARKET_ORDER", "1", "Title", "Body", "mkt");
        msg.setCorrelationId("corr-abc");

        boolean accepted = client.publishDomainEvent(msg);
        assertThat(accepted).isTrue();

        ArgumentCaptor<HttpEntity<DomainEventMessage>> entityCaptor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForEntity(
                eq("http://notification:8093/api/notifications/events/message"),
                entityCaptor.capture(),
                eq(Map.class));
        assertThat(entityCaptor.getValue().getHeaders().getFirst("X-Internal-Service-Key")).isEqualTo("svc-secret-key");
        assertThat(entityCaptor.getValue().getHeaders().getFirst("X-Correlation-Id")).isEqualTo("corr-abc");
    }

    @Test
    void relayMarksSentOnSuccessAndDeadLettersAfterMaxRetries() throws Exception {
        NotificationClient client = new NotificationClient(restTemplate, "http://notification:8093", "svc-key");
        DomainEventOutboxRelay relay = new DomainEventOutboxRelay(outboxRepository, client, objectMapper);

        DomainEventMessage msg = DomainEventMessage.create(
                "MARKETPLACE_ORDER_STATUS_CHANGED", 5L, 6L, "MARKET_ORDER", "55", "Updated", "Shipped", "mkt");
        DomainEventOutboxEntity pending = DomainEventOutboxEntity.builder()
                .id(77L)
                .eventId(msg.getEventId())
                .eventType(msg.getEventType())
                .payloadJson(objectMapper.writeValueAsString(msg))
                .status(OutboxStatus.PENDING)
                .retryCount(1)
                .maxRetries(2)
                .nextAttemptAt(Instant.now().minusSeconds(1))
                .build();

        when(outboxRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                eq(OutboxStatus.PENDING), any(Instant.class), any(Pageable.class)))
                .thenReturn(List.of(pending));
        when(outboxRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenThrow(new RuntimeException("connection refused"));

        int dispatched = relay.dispatchPendingEvents();
        assertThat(dispatched).isZero();
        assertThat(pending.getStatus()).isEqualTo(OutboxStatus.DEAD_LETTER);
        assertThat(pending.getRetryCount()).isEqualTo(2);
        assertThat(pending.getLastError()).isEqualTo("Notification service rejected event delivery");

        when(outboxRepository.findById(77L)).thenReturn(Optional.of(pending));
        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(new ResponseEntity<>(Map.of("ok", true), HttpStatus.OK));

        boolean replayed = relay.replayDeadLetter(77L);
        assertThat(replayed).isTrue();
        assertThat(pending.getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(pending.getSentAt()).isNotNull();
    }
}
