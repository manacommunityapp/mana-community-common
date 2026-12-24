package com.manacommunity.common.security;

import com.manacommunity.common.exception.UnauthorizedActionException;
import com.manacommunity.common.user.security.UserPrincipal;
import org.springframework.security.core.GrantedAuthority;

import java.util.Objects;
import java.util.Set;

/** Community and role checks on numeric platform ids. Every failure is a 403. */
public final class TenantAccessGuard {

    private static final String SUPER_ADMIN = "SUPER_ADMIN";
    private static final Set<String> MANAGER_ROLES = Set.of(
            "FACILITY_MANAGER", "COMMUNITY_ADMIN", "ADMIN", SUPER_ADMIN);

    private TenantAccessGuard() {}

    public static Long userId(UserPrincipal principal) {
        if (principal == null || principal.getId() == null) {
            throw new UnauthorizedActionException("Authentication required");
        }
        return principal.getId();
    }

    /** The caller's own community, for things done as a member of it. SUPER_ADMIN gets no exception. */
    public static Long ownCommunityId(UserPrincipal principal) {
        userId(principal);
        if (principal.getCommunityId() == null) {
            throw new UnauthorizedActionException("Community context required");
        }
        return principal.getCommunityId();
    }

    /** The community a request acts on: the caller's own. Only SUPER_ADMIN may name a different one. */
    public static Long resolveCommunityId(UserPrincipal principal, Long requested) {
        if (requested != null && isSuperAdmin(principal)) {
            return requested;
        }
        Long own = ownCommunityId(principal);
        if (requested != null && !own.equals(requested)) {
            throw new UnauthorizedActionException("Access denied: cross-community request rejected");
        }
        return own;
    }

    public static boolean inSameCommunity(UserPrincipal principal, Long recordCommunityId) {
        userId(principal);
        return isSuperAdmin(principal)
                || (recordCommunityId != null && recordCommunityId.equals(principal.getCommunityId()));
    }

    public static void assertSameCommunity(UserPrincipal principal, Long recordCommunityId) {
        if (!inSameCommunity(principal, recordCommunityId)) {
            throw new UnauthorizedActionException("Access denied: record belongs to another community");
        }
    }

    /** As {@link #assertSameCommunity}, but SUPER_ADMIN must belong to the community too. */
    public static void assertMember(UserPrincipal principal, Long recordCommunityId) {
        if (!Objects.equals(ownCommunityId(principal), recordCommunityId)) {
            throw new UnauthorizedActionException("Access denied: only members of this community can do this");
        }
    }

    public static boolean isManagerOf(UserPrincipal principal, Long communityId) {
        return inSameCommunity(principal, communityId) && isManager(principal);
    }

    public static void assertManagerOf(UserPrincipal principal, Long communityId) {
        assertSameCommunity(principal, communityId);
        if (!isManager(principal)) {
            throw new UnauthorizedActionException("Access denied: community admin role required");
        }
    }

    public static void assertSuperAdmin(UserPrincipal principal) {
        if (!isSuperAdmin(principal)) {
            throw new UnauthorizedActionException("Access denied: platform admin role required");
        }
    }

    public static boolean isSuperAdmin(UserPrincipal principal) {
        return hasRole(principal, SUPER_ADMIN);
    }

    public static boolean isManager(UserPrincipal principal) {
        return MANAGER_ROLES.stream().anyMatch(role -> hasRole(principal, role));
    }

    private static boolean hasRole(UserPrincipal principal, String role) {
        if (principal == null || principal.getAuthorities() == null) return false;
        for (GrantedAuthority authority : principal.getAuthorities()) {
            if (("ROLE_" + role).equalsIgnoreCase(authority.getAuthority())) return true;
        }
        return false;
    }
}
