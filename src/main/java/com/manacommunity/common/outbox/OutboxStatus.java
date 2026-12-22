package com.manacommunity.common.outbox;

public enum OutboxStatus {
    PENDING,
    SENT,
    DEAD_LETTER
}
