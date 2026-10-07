package com.manacommunity.common.security;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Enterprise Idempotency Protection Engine.
 * Guards mutating operations (POST, PUT, PATCH) against network duplicates and double-submissions.
 */
@Slf4j
@Service
public class IdempotencyService {

    public enum ExecutionState {
        PROCESSING,
        COMPLETED
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CachedResponse {
        private ExecutionState state;
        private int status;
        private String contentType;
        private byte[] body;
        private long createdAt;
    }

    private static final long DEFAULT_TTL_MS = 24 * 60 * 60 * 1000L; // 24 hours
    private static final int MAX_ENTRIES = 50_000;

    private final Map<String, CachedResponse> store = new ConcurrentHashMap<>();

    /**
     * Atomically marks an idempotency key as PROCESSING.
     * Returns true if key was claimed; false if key already exists.
     */
    public boolean tryAcquire(String idempotencyKey) {
        cleanExpiredEntries();
        CachedResponse candidate = CachedResponse.builder()
                .state(ExecutionState.PROCESSING)
                .createdAt(System.currentTimeMillis())
                .build();

        CachedResponse existing = store.putIfAbsent(idempotencyKey, candidate);
        return existing == null;
    }

    public CachedResponse get(String idempotencyKey) {
        return store.get(idempotencyKey);
    }

    public void complete(String idempotencyKey, int status, String contentType, byte[] body) {
        CachedResponse cached = CachedResponse.builder()
                .state(ExecutionState.COMPLETED)
                .status(status)
                .contentType(contentType)
                .body(body)
                .createdAt(System.currentTimeMillis())
                .build();
        store.put(idempotencyKey, cached);
        log.debug("Idempotency key [{}] completed with status {}", idempotencyKey, status);
    }

    public void remove(String idempotencyKey) {
        store.remove(idempotencyKey);
    }

    private void cleanExpiredEntries() {
        if (store.size() > MAX_ENTRIES) {
            long now = System.currentTimeMillis();
            store.entrySet().removeIf(entry -> now - entry.getValue().getCreatedAt() > DEFAULT_TTL_MS);
        }
    }
}
