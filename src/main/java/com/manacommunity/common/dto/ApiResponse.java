package com.manacommunity.common.dto;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Generic API response wrapper used across microservices.
 * Provides consistent success/error structure with optional metadata.
 */
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        Map<String, Object> meta,
        LocalDateTime timestamp
) {
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, null, data, null, LocalDateTime.now());
    }

    public static <T> ApiResponse<T> ok(T data) {
        return success(data);
    }

    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(true, message, data, null, LocalDateTime.now());
    }

    public static <T> ApiResponse<T> ok(T data, String message) {
        return success(message, data);
    }

    public static <T> ApiResponse<T> success(String message, T data, Map<String, Object> meta) {
        return new ApiResponse<>(true, message, data, meta, LocalDateTime.now());
    }

    public static <T> ApiResponse<T> error(String message) {
        return new ApiResponse<>(false, message, null, null, LocalDateTime.now());
    }

    public static <T> ApiResponse<T> error(String message, Map<String, Object> meta) {
        return new ApiResponse<>(false, message, null, meta, LocalDateTime.now());
    }
}
