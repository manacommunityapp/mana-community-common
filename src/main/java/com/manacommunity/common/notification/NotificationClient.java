package com.manacommunity.common.notification;

import com.manacommunity.common.event.DomainEventMessage;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Enterprise client for publishing domain events and notifications to
 * the central notification service (mana-community-notification).
 * Automatically injects distributed tracing and correlation identifiers.
 */
@Slf4j
@Component
public class NotificationClient {

    public static final String INTERNAL_SERVICE_KEY_HEADER = "X-Internal-Service-Key";

    private final RestTemplate restTemplate;
    private final String notificationServiceUrl;
    private final String internalServiceKey;

    @org.springframework.beans.factory.annotation.Autowired
    public NotificationClient(
            @Value("${notification.service.url:http://localhost:8093}") String notificationServiceUrl,
            @Value("${notification.internal.service-key:${INTERNAL_SERVICE_KEY:}}") String internalServiceKey
    ) {
        this.restTemplate = new RestTemplate();
        this.notificationServiceUrl = notificationServiceUrl;
        this.internalServiceKey = internalServiceKey;
    }

    public NotificationClient(RestTemplate restTemplate, String notificationServiceUrl) {
        this(restTemplate, notificationServiceUrl, null);
    }

    public NotificationClient(RestTemplate restTemplate, String notificationServiceUrl, String internalServiceKey) {
        this.restTemplate = restTemplate;
        this.notificationServiceUrl = notificationServiceUrl;
        this.internalServiceKey = internalServiceKey;
    }

    /**
     * Publishes a domain event to the central notification service.
     *
     * @param event The domain event envelope
     * @return true if successfully accepted by the notification service, false otherwise
     */
    public boolean publishDomainEvent(DomainEventMessage event) {
        if (event == null) {
            log.warn("[NotificationClient] Cannot publish null DomainEventMessage");
            return false;
        }

        // Enrich with active MDC correlation and tracing context if not already populated
        String correlationId = MDC.get("correlationId");
        if (event.getCorrelationId() == null && correlationId != null) {
            event.setCorrelationId(correlationId);
        }

        String traceparent = MDC.get("traceparent");
        if (event.getTraceparent() == null && traceparent != null) {
            event.setTraceparent(traceparent);
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            if (event.getCorrelationId() != null) {
                headers.set("X-Correlation-Id", event.getCorrelationId());
            }
            if (event.getTraceparent() != null) {
                headers.set("traceparent", event.getTraceparent());
            }
            if (internalServiceKey != null && !internalServiceKey.isBlank()) {
                headers.set(INTERNAL_SERVICE_KEY_HEADER, internalServiceKey.trim());
            }

            HttpEntity<DomainEventMessage> requestEntity = new HttpEntity<>(event, headers);
            String targetEndpoint = notificationServiceUrl + "/api/notifications/events/message";

            log.debug("[NotificationClient] Publishing event {} to {}", event.getEventType(), targetEndpoint);
            ResponseEntity<Map> response = restTemplate.postForEntity(targetEndpoint, requestEntity, Map.class);

            if (response.getStatusCode().is2xxSuccessful()) {
                log.info("[NotificationClient] Event {} successfully accepted (EventId: {})", event.getEventType(), event.getEventId());
                return true;
            } else {
                log.warn("[NotificationClient] Event {} rejected with status {}", event.getEventType(), response.getStatusCode());
                return false;
            }
        } catch (Exception ex) {
            log.error("[NotificationClient] Failed to publish event {} to notification service: {}", event.getEventType(), ex.getMessage());
            return false;
        }
    }

    /**
     * Helper to dispatch a direct alert notification via the central notification service.
     */
    public boolean sendDirectNotification(
            Long targetUserId,
            Long communityId,
            String title,
            String message,
            String priority,
            String producerService
    ) {
        DomainEventMessage msg = DomainEventMessage.builder()
                .eventType("COMMUNITY_DIRECT_NOTIFICATION")
                .targetUserId(targetUserId)
                .communityId(communityId)
                .title(title)
                .message(message)
                .priority(priority != null ? priority : "NORMAL")
                .producerService(producerService)
                .build();

        return publishDomainEvent(msg);
    }
}