package com.manacommunity.common.exception;

import org.springframework.http.HttpStatus;

/** Thrown when a service-layer input validation check fails. */
public class InvalidInputException extends ManaCommunityException {

    public InvalidInputException(String message) {
        super(message, HttpStatus.BAD_REQUEST, "INVALID_INPUT");
    }
}
