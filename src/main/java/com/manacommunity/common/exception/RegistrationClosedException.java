package com.manacommunity.common.exception;

import org.springframework.http.HttpStatus;

/** Thrown when registration for an event/activity is closed. */
public class RegistrationClosedException extends ManaCommunityException {
    public RegistrationClosedException(String eventName) {
        super("Registration is closed for '" + eventName + "'.", HttpStatus.CONFLICT, "REGISTRATION_CLOSED");
    }
    public RegistrationClosedException(String eventName, String status) {
        super("Registration is closed for '" + eventName + "' (status: " + status + ").", HttpStatus.CONFLICT, "REGISTRATION_CLOSED");
    }
    public RegistrationClosedException() {
        super("Registration is closed.", HttpStatus.CONFLICT, "REGISTRATION_CLOSED");
    }
}
