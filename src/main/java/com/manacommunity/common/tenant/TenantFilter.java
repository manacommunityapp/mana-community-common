package com.manacommunity.common.tenant;

import com.manacommunity.common.user.security.UserPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Servlet filter that establishes hierarchical multi-tenant identifiers for the
 * request lifecycle and populates {@link TenantContext}.
 *
 * <p>When the request is authenticated with a {@link UserPrincipal}, the caller's
 * verified community membership takes precedence over client-supplied headers:
 * non-{@code SUPER_ADMIN} principals are locked to {@code principal.getCommunityId()}
 * and any conflicting {@code X-Community-Id} header is rejected with {@code 403 Forbidden}.</p>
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

        Long headerOrgId = parseLongHeader(request, ORG_HEADER);
        Long headerCommunityId = parseLongHeader(request, COMMUNITY_HEADER);

        UserPrincipal principal = resolveAuthenticatedPrincipal();
        Long effectiveCommunityId = headerCommunityId;

        if (principal != null) {
            boolean isSuperAdmin = principal.getAuthorities() != null && principal.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_SUPER_ADMIN".equalsIgnoreCase(a.getAuthority()));
            Long principalCommunityId = principal.getCommunityId();

            if (!isSuperAdmin) {
                if (headerCommunityId != null && (principalCommunityId == null || !principalCommunityId.equals(headerCommunityId))) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"status\":403,\"error\":\"FORBIDDEN\",\"message\":\"Cross-community access denied\"}");
                    return;
                }
                effectiveCommunityId = principalCommunityId;
            } else if (effectiveCommunityId == null) {
                effectiveCommunityId = principalCommunityId;
            }
        }

        String legacyTenant = request.getHeader(LEGACY_TENANT_HEADER);
        if (effectiveCommunityId == null && principal == null && legacyTenant != null && !legacyTenant.isBlank()) {
            TenantContext.setTenantId(legacyTenant.trim().toLowerCase());
        }

        TenantContext ctx = TenantContext.builder()
                .organizationId(headerOrgId != null ? headerOrgId : TenantContext.DEFAULT_ORG_ID)
                .communityId(effectiveCommunityId != null ? effectiveCommunityId : TenantContext.getCommunityId())
                .userId(principal != null ? principal.getId() : null)
                .schema(TenantContext.getTenantId())
                .build();
        TenantContext.setContext(ctx);

        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private UserPrincipal resolveAuthenticatedPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof UserPrincipal up) {
            return up;
        }
        return null;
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
