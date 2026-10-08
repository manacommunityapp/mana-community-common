package com.manacommunity.common.tenant;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Servlet filter that extracts hierarchical multi-tenant identifiers from HTTP headers
 * and populates {@link TenantContext} for the request lifecycle.
 *
 * Headers supported:
 * <ul>
 *   <li>{@code X-Organization-Id}: Top-level organization / enterprise builder ID</li>
 *   <li>{@code X-Community-Id}: Society / property community ID</li>
 *   <li>{@code X-Tenant-ID}: Legacy schema or tenant identifier (e.g. {@code community_123})</li>
 * </ul>
 */
@Component
@Order(1)
public class TenantFilter extends OncePerRequestFilter {

    public static final String ORG_HEADER = "X-Organization-Id";
    public static final String COMMUNITY_HEADER = "X-Community-Id";
    public static final String LEGACY_TENANT_HEADER = "X-Tenant-ID";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        Long orgId = parseLongHeader(request, ORG_HEADER);
        Long communityId = parseLongHeader(request, COMMUNITY_HEADER);

        String legacyTenant = request.getHeader(LEGACY_TENANT_HEADER);
        if (communityId == null && legacyTenant != null && !legacyTenant.isBlank()) {
            TenantContext.setTenantId(legacyTenant.trim().toLowerCase());
        }

        TenantContext ctx = TenantContext.builder()
                .organizationId(orgId != null ? orgId : TenantContext.DEFAULT_ORG_ID)
                .communityId(communityId != null ? communityId : TenantContext.getCommunityId())
                .schema(TenantContext.getTenantId())
                .build();
        TenantContext.setContext(ctx);

        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private Long parseLongHeader(HttpServletRequest request, String headerName) {
        String val = request.getHeader(headerName);
        if (val == null || val.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(val.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
