package com.manacommunity.common.exception;

import org.springframework.http.HttpStatus;

/** Thrown when a community invite code is invalid or expired. */
public class InvalidInviteCodeException extends ManaCommunityException {
    public InvalidInviteCodeException(String code) {
        super("Invalid or expired invite code: '" + code + "'.", HttpStatus.BAD_REQUEST, "INVALID_INVITE_CODE");
    }
}
