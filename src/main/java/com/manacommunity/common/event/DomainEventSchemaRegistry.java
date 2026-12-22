package com.manacommunity.common.event;

import lombok.Builder;
import lombok.Data;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Enterprise Event Contract & Schema Registry for Mana Community microservices.
 * Defines supported event types, versions, schema contracts, and producing domains.
 */
public class DomainEventSchemaRegistry {

    @Data
    @Builder
    public static class EventSchemaDefinition {
        private String eventType;
        private String currentVersion;
        private List<String> supportedVersions;
        private String domain;
        private String producingService;
        private String description;
        private List<String> requiredMetadataKeys;
    }

    private static final Map<String, EventSchemaDefinition> SCHEMA_CATALOG = new ConcurrentHashMap<>();

    static {
        // === Auth / Identity ===
        register(EventSchemaDefinition.builder()
                .eventType("AUTH_USER_REGISTERED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Identity")
                .producingService("mana-community-auth")
                .description("Emitted when a new user completes registration")
                .requiredMetadataKeys(List.of("email", "role"))
                .build());

        // === Marketplace ===
        register(EventSchemaDefinition.builder()
                .eventType("MARKETPLACE_ORDER_PLACED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Marketplace")
                .producingService("mana-community-marketplace")
                .description("Emitted when an order checkout completes")
                .requiredMetadataKeys(List.of("orderId", "amount", "buyerId"))
                .build());

        register(EventSchemaDefinition.builder()
                .eventType("MARKETPLACE_ORDER_STATUS_CHANGED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Marketplace")
                .producingService("mana-community-marketplace")
                .description("Emitted when a marketplace order transitions to a new fulfillment state")
                .requiredMetadataKeys(List.of("orderId", "orderNumber", "previousStatus", "newStatus"))
                .build());

        register(EventSchemaDefinition.builder()
                .eventType("MARKETPLACE_REFUND_COMPLETED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Marketplace")
                .producingService("mana-community-marketplace")
                .description("Emitted when an escrow refund finishes processing")
                .requiredMetadataKeys(List.of("orderId", "refundAmount", "reason"))
                .build());

        // === Finance ===
        register(EventSchemaDefinition.builder()
                .eventType("FINANCE_INVOICE_GENERATED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Finance")
                .producingService("mana-community-finance")
                .description("Emitted when community maintenance invoice is generated")
                .requiredMetadataKeys(List.of("invoiceId", "totalAmount", "dueDate"))
                .build());

        register(EventSchemaDefinition.builder()
                .eventType("FINANCE_PAYMENT_RECEIVED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Finance")
                .producingService("mana-community-finance")
                .description("Emitted when an invoice balance is credited")
                .requiredMetadataKeys(List.of("invoiceId", "amountPaid", "transactionId"))
                .build());

        // === Payment ===
        register(EventSchemaDefinition.builder()
                .eventType("PAYMENT_CAPTURED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Payment")
                .producingService("mana-community-payment")
                .description("Emitted when webhook confirms successful gateway capture")
                .requiredMetadataKeys(List.of("paymentIntentId", "gatewayReference"))
                .build());

        // === Sports ===
        register(EventSchemaDefinition.builder()
                .eventType("SPORTS_AUCTION_BID_PLACED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Sports")
                .producingService("mana-community-sports")
                .description("Emitted during real-time tournament player auction bidding")
                .requiredMetadataKeys(List.of("tournamentId", "playerId", "bidAmount", "teamId"))
                .build());

        // === Events ===
        register(EventSchemaDefinition.builder()
                .eventType("EVENTS_REGISTRATION_CONFIRMED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Events")
                .producingService("mana-community-events")
                .description("Emitted when attendee ticket is confirmed")
                .requiredMetadataKeys(List.of("eventId", "ticketNumber", "attendeeId"))
                .build());

        // === Emergency ===
        register(EventSchemaDefinition.builder()
                .eventType("EMERGENCY_SOS_TRIGGERED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Emergency")
                .producingService("mana-community-emergency")
                .description("Urgent resident distress call emitted to guards")
                .requiredMetadataKeys(List.of("location", "severity"))
                .build());

        register(EventSchemaDefinition.builder()
                .eventType("EMERGENCY_ESCALATION_TRIGGERED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Emergency")
                .producingService("mana-community-emergency")
                .description("Emitted when an active emergency escalates to supervisor or police/ambulance")
                .requiredMetadataKeys(List.of("incidentRef", "escalationLevel"))
                .build());

        // === Helpdesk & Service Operations ===
        register(EventSchemaDefinition.builder()
                .eventType("HELPDESK_TICKET_CREATED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Helpdesk")
                .producingService("mana-community-helpdesk")
                .description("Emitted when a resident creates a new helpdesk ticket")
                .requiredMetadataKeys(List.of("ticketNumber", "category", "priority"))
                .build());

        register(EventSchemaDefinition.builder()
                .eventType("HELPDESK_SLA_BREACHED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Helpdesk")
                .producingService("mana-community-helpdesk")
                .description("Emitted when a helpdesk ticket SLA expires without resolution")
                .requiredMetadataKeys(List.of("ticketNumber", "slaDeadline"))
                .build());

        // === Resource Booking Operations ===
        register(EventSchemaDefinition.builder()
                .eventType("RESOURCE_BOOKING_APPROVED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("ResourceBooking")
                .producingService("mana-community-resource-booking")
                .description("Emitted when a manager approves a reserved community facility")
                .requiredMetadataKeys(List.of("bookingId", "resourceName", "bookingDate"))
                .build());

        // === Parking & ANPR Security ===
        register(EventSchemaDefinition.builder()
                .eventType("ANPR_UNAUTHORIZED_ENTRY_DETECTED")
                .currentVersion("1.0.0")
                .supportedVersions(List.of("1.0.0"))
                .domain("Parking")
                .producingService("mana-community-parking")
                .description("Emitted when an unrecognized vehicle plate attempts barrier access")
                .requiredMetadataKeys(List.of("gateId", "licensePlate", "confidence"))
                .build());
    }

    public static void register(EventSchemaDefinition schema) {
        SCHEMA_CATALOG.put(schema.getEventType(), schema);
    }

    public static Optional<EventSchemaDefinition> getSchema(String eventType) {
        return Optional.ofNullable(SCHEMA_CATALOG.get(eventType));
    }

    public static List<EventSchemaDefinition> getAllSchemas() {
        return new ArrayList<>(SCHEMA_CATALOG.values());
    }

    public static boolean isVersionSupported(String eventType, String version) {
        EventSchemaDefinition schema = SCHEMA_CATALOG.get(eventType);
        if (schema == null) {
            return true; // allow uncatalogued custom events
        }
        return schema.getSupportedVersions().contains(version);
    }
}