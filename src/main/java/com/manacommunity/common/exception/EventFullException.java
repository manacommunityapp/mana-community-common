package com.manacommunity.common.exception;

import org.springframework.http.HttpStatus;

/** Thrown when an event has reached its maximum participant capacity. */
public class EventFullException extends ManaCommunityException {
    public EventFullException(String eventName) {
        super("Event '" + eventName + "' is full. No more registrations are accepted.", HttpStatus.CONFLICT, "EVENT_FULL");
    }
    public EventFullException(String eventName, int maxParticipants) {
        super("Event '" + eventName + "' is full (max " + maxParticipants + " participants).", HttpStatus.CONFLICT, "EVENT_FULL");
    }
    public EventFullException() {
        super("Event is full.", HttpStatus.CONFLICT, "EVENT_FULL");
    }
}
