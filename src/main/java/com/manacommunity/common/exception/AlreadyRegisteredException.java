package com.manacommunity.common.exception;

import org.springframework.http.HttpStatus;

/** Thrown when a user tries to register for something they have already registered for. */
public class AlreadyRegisteredException extends ManaCommunityException {
    public AlreadyRegisteredException(String subject) {
        super("You are already registered for '" + subject + "'.", HttpStatus.CONFLICT, "ALREADY_REGISTERED");
    }
    public AlreadyRegisteredException() {
        super("You are already registered.", HttpStatus.CONFLICT, "ALREADY_REGISTERED");
    }
}
