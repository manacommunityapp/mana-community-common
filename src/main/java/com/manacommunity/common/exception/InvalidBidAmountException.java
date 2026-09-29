package com.manacommunity.common.exception;

import org.springframework.http.HttpStatus;

/** Thrown when an auction bid amount is invalid (too low, too high, or non-positive). */
public class InvalidBidAmountException extends ManaCommunityException {
    public InvalidBidAmountException(String message) {
        super(message, HttpStatus.BAD_REQUEST, "INVALID_BID_AMOUNT");
    }
}
