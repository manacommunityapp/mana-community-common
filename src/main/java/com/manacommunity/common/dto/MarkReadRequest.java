package com.manacommunity.common.dto;

import java.util.List;

/**
 * Request body for marking specific notifications as read.
 */
public record MarkReadRequest(List<Long> notificationIds) {}
