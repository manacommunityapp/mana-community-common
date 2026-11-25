package com.manacommunity.common.event;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Standard enterprise domain event envelope for Mana Community services.
 * Compatible with Kafka, RabbitMQ, and direct REST event ingestion.
 * Supports explicit schema versioning and distributed tracing propagation.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DomainEventMessage implements Serializable {

    private static final long serialVersionUID = 2L;

    public static final String DEFAULT_SCHEMA_VERSION = "1.0.0";

    @Builder.Default
    private String schemaVersion = DEFAULT_SCHEMA_VERSION;

    @Builder.Default
    private String eventId = UUID.randomUUID().toString();

    @NotBlank(message = "eventType is required")
    private String eventType;

    private Long communityId;

    private Long organizationId;

    private Long targetUserId;

    private String entityType;

    private String entityId;

    private String title;

    private String message;

    @Builder.Default
    private String priority = "NORMAL"; // LOW, NORMAL, HIGH, URGENT

    private String actionUrl;

    private String producerService;

    private String correlationId;

    private String traceparent;

    @Builder.Default
    private String timestamp = Instant.now().toString();

    private Map<String, Object> metadata;

    public static DomainEventMessage create(
            String eventType,
            Long communityId,
            Long targetUserId,
            String entityType,
            String entityId,
            String title,
            String message,
            String producerService
    ) {
        return DomainEventMessage.builder()
                .schemaVersion(DEFAULT_SCHEMA_VERSION)
                .eventId(UUID.randomUUID().toString())
                .eventType(eventType)
                .communityId(communityId)
                .targetUserId(targetUserId)
                .entityType(entityType)
                .entityId(entityId)
                .title(title)
                .message(message)
                .producerService(producerService)
                .timestamp(Instant.now().toString())
                .priority("NORMAL")
                .build();
    }
}