package com.manacommunity.common.exception;

import org.springframework.http.HttpStatus;

/** Thrown when a team or user does not have enough budget for an operation. */
public class InsufficientBudgetException extends ManaCommunityException {
    public InsufficientBudgetException(String entityName, long bidAmount, long remainingBudget) {
        super("'" + entityName + "' has insufficient budget. Bid: " + bidAmount + ", Remaining: " + remainingBudget + ".",
                HttpStatus.BAD_REQUEST, "INSUFFICIENT_BUDGET");
    }
    public InsufficientBudgetException(String message) {
        super(message, HttpStatus.BAD_REQUEST, "INSUFFICIENT_BUDGET");
    }
}
