package com.manacommunity.common.outbox;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Transactional outbox record written alongside domain state mutations
 * so event publication survives downstream notification outages without
 * blocking user-facing requests on external SMS/email providers.
 */
@Entity
@Table(
        name = "domain_event_outbox",
        indexes = {
                @Index(name = "idx_outbox_status_next_attempt", columnList = "status,next_attempt_at"),
                @Index(name = "idx_outbox_community_created", columnList = "community_id,created_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DomainEventOutboxEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 128)
    private String eventType;

    @Column(name = "schema_version", nullable = false, length = 32)
    @Builder.Default
    private String schemaVersion = "1.0.0";

    @Column(name = "community_id")
    private Long communityId;

    @Column(name = "organization_id")
    private Long organizationId;

    @Column(name = "target_user_id")
    private Long targetUserId;

    @Column(name = "entity_type", length = 64)
    private String entityType;

    @Column(name = "entity_id", length = 64)
    private String entityId;

    @Column(name = "priority", nullable = false, length = 16)
    @Builder.Default
    private String priority = "NORMAL";

    @Column(name = "producer_service", length = 100)
    private String producerService;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(name = "traceparent", length = 128)
    private String traceparent;

    @Lob
    @Column(name = "payload_json", nullable = false)
    private String payloadJson;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    @Builder.Default
    private OutboxStatus status = OutboxStatus.PENDING;

    @Column(name = "retry_count", nullable = false)
    @Builder.Default
    private int retryCount = 0;

    @Column(name = "max_retries", nullable = false)
    @Builder.Default
    private int maxRetries = 5;

    @Column(name = "next_attempt_at", nullable = false)
    @Builder.Default
    private Instant nextAttemptAt = Instant.now();

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) this.createdAt = now;
        this.updatedAt = now;
        if (this.nextAttemptAt == null) this.nextAttemptAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
