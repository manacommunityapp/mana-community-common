package com.manacommunity.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Establishes a per-request correlation ID, request ID, and W3C traceparent,
 * making them available to every log line via SLF4J's MDC, so requests can be
 * traced end-to-end across Gateway and microservices.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String TRACEPARENT_HEADER = "traceparent";

    public static final String MDC_CORRELATION_ID = "correlationId";
    public static final String MDC_REQUEST_ID = "requestId";
    public static final String MDC_TRACEPARENT = "traceparent";
    public static final String MDC_USER_ID = "userId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String correlationId = resolveHeader(request, CORRELATION_ID_HEADER);
        String requestId = resolveHeader(request, REQUEST_ID_HEADER);
        String traceparent = request.getHeader(TRACEPARENT_HEADER);

        if (traceparent == null || traceparent.isBlank()) {
            String traceId = correlationId.replace("-", "");
            if (traceId.length() < 32) {
                traceId = String.format("%-32s", traceId).replace(' ', '0');
            } else if (traceId.length() > 32) {
                traceId = traceId.substring(0, 32);
            }
            String spanId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            traceparent = "00-" + traceId + "-" + spanId + "-01";
        }

        MDC.put(MDC_CORRELATION_ID, correlationId);
        MDC.put(MDC_REQUEST_ID, requestId);
        MDC.put(MDC_TRACEPARENT, traceparent);

        response.setHeader(CORRELATION_ID_HEADER, correlationId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        response.setHeader(TRACEPARENT_HEADER, traceparent);

        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_CORRELATION_ID);
            MDC.remove(MDC_REQUEST_ID);
            MDC.remove(MDC_TRACEPARENT);
            MDC.remove(MDC_USER_ID);
        }
    }

    private String resolveHeader(HttpServletRequest request, String headerName) {
        String incoming = request.getHeader(headerName);
        if (incoming != null && !incoming.isBlank() && incoming.length() <= 64) {
            return incoming.replaceAll("[^a-zA-Z0-9\\-]", "");
        }
        return UUID.randomUUID().toString();
    }
}