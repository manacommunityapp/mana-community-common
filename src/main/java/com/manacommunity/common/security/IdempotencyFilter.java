package com.manacommunity.common.security;

import com.manacommunity.common.tenant.TenantContext;
import com.manacommunity.common.user.security.UserPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * HTTP filter enforcing idempotency on mutating operations (POST, PUT, PATCH)
 * when the 'Idempotency-Key' header is supplied.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    private static final Set<String> MUTATING_METHODS = Set.of("POST", "PUT", "PATCH");

    private final IdempotencyService idempotencyService;

    public IdempotencyFilter(@org.springframework.beans.factory.annotation.Autowired(required = false) IdempotencyService idempotencyService) {
        this.idempotencyService = idempotencyService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String method = request.getMethod().toUpperCase();
        String idempotencyKey = request.getHeader(IDEMPOTENCY_HEADER);

        if (idempotencyService == null || idempotencyKey == null || idempotencyKey.isBlank() || !MUTATING_METHODS.contains(method)) {
            filterChain.doFilter(request, response);
            return;
        }

        String rawKey = idempotencyKey.trim();
        String scopedKey = buildScopedKey(request, method, rawKey);

        // Check existing state
        IdempotencyService.CachedResponse existing = idempotencyService.get(scopedKey);
        if (existing != null) {
            if (existing.getState() == IdempotencyService.ExecutionState.PROCESSING) {
                // Another request with the same key is currently running
                writeConflict(request, response, rawKey);
                return;
            } else if (existing.getState() == IdempotencyService.ExecutionState.COMPLETED) {
                // Return cached response
                log.debug("Serving idempotent cached response for scoped key [{}]", scopedKey);
                response.setStatus(existing.getStatus());
                if (existing.getContentType() != null) {
                    response.setContentType(existing.getContentType());
                }
                response.setHeader("X-Cache-Lookup", "HIT-IDEMPOTENT");
                if (existing.getBody() != null) {
                    response.getOutputStream().write(existing.getBody());
                }
                return;
            }
        }

        // Try to acquire lock
        boolean acquired = idempotencyService.tryAcquire(scopedKey);
        if (!acquired) {
            writeConflict(request, response, rawKey);
            return;
        }

        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);
        try {
            filterChain.doFilter(request, responseWrapper);
            byte[] body = responseWrapper.getContentAsByteArray();
            idempotencyService.complete(scopedKey, responseWrapper.getStatus(), responseWrapper.getContentType(), body);
            responseWrapper.copyBodyToResponse();
        } catch (Exception ex) {
            idempotencyService.remove(scopedKey);
            throw ex;
        }
    }

    private String buildScopedKey(HttpServletRequest request, String method, String rawKey) {
        String tenantPart = TenantContext.getCommunityId() != null
                ? "c:" + TenantContext.getCommunityId()
                : "s:" + TenantContext.getTenantId();
        String userPart = "anon";
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()) {
            if (auth.getPrincipal() instanceof UserPrincipal up && up.getId() != null) {
                userPart = "u:" + up.getId();
            } else if (auth.getName() != null && !auth.getName().isBlank()) {
                userPart = "u:" + auth.getName();
            }
        }
        return tenantPart + "|" + userPart + "|" + method + "|" + request.getRequestURI() + "|" + rawKey;
    }

    private void writeConflict(HttpServletRequest request, HttpServletResponse response, String key) throws IOException {
        response.setStatus(HttpServletResponse.SC_CONFLICT); // 409 Conflict
        response.setContentType("application/json");
        String body = "{"
                + "\"timestamp\":\"" + LocalDateTime.now() + "\","
                + "\"status\":409,"
                + "\"error\":\"IDEMPOTENCY_CONFLICT\","
                + "\"message\":\"A request with Idempotency-Key '" + key + "' is currently being processed.\","
                + "\"path\":\"" + request.getRequestURI() + "\"}";
        response.getWriter().write(body);
    }
}
