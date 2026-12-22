package com.manacommunity.common.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.manacommunity.common.event.DomainEventMessage;
import com.manacommunity.common.security.CorrelationIdFilter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Writes domain events into the service-local {@code domain_event_outbox} table
 * inside the caller's database transaction so committed business changes are never
 * lost when the notification service or external delivery channels are unavailable.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DomainEventOutboxService {

    private static final int DEFAULT_MAX_RETRIES = 5;

    private final DomainEventOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public DomainEventOutboxEntity enqueue(DomainEventMessage event) {
        return enqueue(event, DEFAULT_MAX_RETRIES);
    }

    @Transactional
    public DomainEventOutboxEntity enqueue(DomainEventMessage event, int maxRetries) {
        if (event == null || event.getEventType() == null || event.getEventType().isBlank()) {
            throw new IllegalArgumentException("DomainEventMessage with non-blank eventType is required");
        }
        if (event.getEventId() == null || event.getEventId().isBlank()) {
            event.setEventId(UUID.randomUUID().toString());
        }
        if (event.getSchemaVersion() == null || event.getSchemaVersion().isBlank()) {
            event.setSchemaVersion(DomainEventMessage.DEFAULT_SCHEMA_VERSION);
        }
        if (event.getCorrelationId() == null) {
            event.setCorrelationId(MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID));
        }
        if (event.getTraceparent() == null) {
            event.setTraceparent(MDC.get(CorrelationIdFilter.MDC_TRACEPARENT));
        }

        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize DomainEventMessage " + event.getEventId(), ex);
        }

        Instant now = Instant.now();
        DomainEventOutboxEntity entity = DomainEventOutboxEntity.builder()
                .eventId(event.getEventId())
                .eventType(event.getEventType())
                .schemaVersion(event.getSchemaVersion())
                .communityId(event.getCommunityId())
                .organizationId(event.getOrganizationId())
                .targetUserId(event.getTargetUserId())
                .entityType(event.getEntityType())
                .entityId(event.getEntityId())
                .priority(event.getPriority() != null ? event.getPriority() : "NORMAL")
                .producerService(event.getProducerService())
                .correlationId(event.getCorrelationId())
                .traceparent(event.getTraceparent())
                .payloadJson(payloadJson)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .maxRetries(Math.max(1, maxRetries))
                .nextAttemptAt(now)
                .createdAt(now)
                .updatedAt(now)
                .build();

        DomainEventOutboxEntity saved = outboxRepository.save(entity);
        log.debug("Enqueued outbox event eventId={} eventType={} communityId={}",
                saved.getEventId(), saved.getEventType(), saved.getCommunityId());
        return saved;
    }
}
