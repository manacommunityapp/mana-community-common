package com.manacommunity.common.exception;

import org.springframework.http.HttpStatus;

/** Thrown when a user's age does not meet eligibility requirements. */
public class AgeMismatchException extends ManaCommunityException {
    public AgeMismatchException(int userAge, int minAge, int maxAge, String activityName) {
        super("Your age (" + userAge + " yrs) does not meet the eligibility for '" + activityName
                + "'. Required age: " + minAge + "-" + maxAge + " years.",
                HttpStatus.BAD_REQUEST, "AGE_MISMATCH");
    }
    public AgeMismatchException(String message) {
        super(message, HttpStatus.BAD_REQUEST, "AGE_MISMATCH");
    }
}
