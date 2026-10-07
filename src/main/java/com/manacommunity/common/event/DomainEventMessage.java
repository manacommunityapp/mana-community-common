package com.manacommunity.common.event;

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
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DomainEventMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    @Builder.Default
    private String eventId = UUID.randomUUID().toString();

    private String eventType;

    private Long communityId;

    private Long targetUserId;

    private String entityType;

    private String entityId;

    private String title;

    private String message;

    @Builder.Default
    private String priority = "NORMAL"; // LOW, NORMAL, HIGH, URGENT

    private String actionUrl;

    private String producerService;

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
