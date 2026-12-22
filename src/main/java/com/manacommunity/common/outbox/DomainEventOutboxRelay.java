package com.manacommunity.common.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.manacommunity.common.event.DomainEventMessage;
import com.manacommunity.common.notification.NotificationClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Periodically dispatches due {@link OutboxStatus#PENDING} domain events
 * to {@code mana-notification-service} via {@link NotificationClient},
 * applying exponential backoff and dead-lettering after max retries.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DomainEventOutboxRelay {

    private final DomainEventOutboxRepository outboxRepository;
    private final NotificationClient notificationClient;
    private final ObjectMapper objectMapper;

    @Value("${mana.outbox.batch-size:50}")
    private int batchSize = 50;

    @Value("${mana.outbox.enabled:true}")
    private boolean enabled = true;

    @Scheduled(fixedDelayString = "${mana.outbox.relay-delay-ms:5000}")
    @Transactional
    public int dispatchPendingEvents() {
        if (!enabled) {
            return 0;
        }
        Instant now = Instant.now();
        List<DomainEventOutboxEntity> dueEvents = outboxRepository
                .findByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                        OutboxStatus.PENDING, now, PageRequest.of(0, Math.max(1, batchSize)));

        int dispatched = 0;
        for (DomainEventOutboxEntity record : dueEvents) {
            if (dispatchSingle(record, now)) {
                dispatched++;
            }
        }
        return dispatched;
    }

    @Transactional
    public boolean replayDeadLetter(Long outboxId) {
        DomainEventOutboxEntity record = outboxRepository.findById(outboxId)
                .orElseThrow(() -> new IllegalArgumentException("Outbox entry not found: " + outboxId));
        if (record.getStatus() != OutboxStatus.DEAD_LETTER) {
            return false;
        }
        record.setStatus(OutboxStatus.PENDING);
        record.setRetryCount(0);
        record.setNextAttemptAt(Instant.now());
        record.setLastError(null);
        outboxRepository.save(record);
        return dispatchSingle(record, Instant.now());
    }

    private boolean dispatchSingle(DomainEventOutboxEntity record, Instant attemptTime) {
        try {
            DomainEventMessage message = objectMapper.readValue(record.getPayloadJson(), DomainEventMessage.class);
            if (notificationClient.publishDomainEvent(message)) {
                record.setStatus(OutboxStatus.SENT);
                record.setSentAt(attemptTime);
                record.setLastError(null);
                outboxRepository.save(record);
                return true;
            }
            markFailure(record, attemptTime, "Notification service rejected event delivery");
            return false;
        } catch (Exception ex) {
            markFailure(record, attemptTime, ex.getMessage());
            return false;
        }
    }

    private void markFailure(DomainEventOutboxEntity record, Instant attemptTime, String reason) {
        int nextRetry = record.getRetryCount() + 1;
        record.setRetryCount(nextRetry);
        record.setLastError(truncate(reason, 1000));
        if (nextRetry >= record.getMaxRetries()) {
            record.setStatus(OutboxStatus.DEAD_LETTER);
            log.error("Outbox event moved to DEAD_LETTER eventId={} eventType={} retries={}",
                    record.getEventId(), record.getEventType(), nextRetry);
        } else {
            long delaySeconds = Math.min(3600L, (1L << Math.min(nextRetry - 1, 10)) * 15L);
            record.setNextAttemptAt(attemptTime.plusSeconds(delaySeconds));
            log.warn("Outbox delivery failed for eventId={}, scheduling retry #{} in {}s",
                    record.getEventId(), nextRetry, delaySeconds);
        }
        outboxRepository.save(record);
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) return "Unknown delivery failure";
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
