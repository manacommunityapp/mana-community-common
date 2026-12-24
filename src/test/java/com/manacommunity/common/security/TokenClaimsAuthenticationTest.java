package com.manacommunity.common.security;

import com.manacommunity.common.exception.UnauthorizedActionException;
import com.manacommunity.common.model.Community;
import com.manacommunity.common.user.model.AppUser;
import com.manacommunity.common.user.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;

class TokenClaimsAuthenticationTest {

    private static final String SECRET = "test-secret-key-that-is-at-least-32-chars-long-001";
    private static final String OTHER_SECRET = "other-secret-key-that-is-at-least-32-chars-long-02";

    private final JwtTokenProvider tokens = provider(SECRET);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void accessTokenCarriesTheCallersCommunityRoleNameAndFlat() throws Exception {
        UserPrincipal principal = authenticate(tokens.generateToken(user("RESIDENT", 7L)));

        assertEquals(42L, principal.getId());
        assertEquals(7L, principal.getCommunityId());
        assertEquals("Asha Rao", principal.getUser().getFullName());
        assertEquals("B-402", principal.getUser().getFlatNo());
        assertEquals("ROLE_RESIDENT", principal.getAuthorities().iterator().next().getAuthority());
    }

    @Test
    void refreshForgedAndGarbageTokensDoNotAuthenticate() throws Exception {
        AppUser user = user("SUPER_ADMIN", 7L);
        assertNull(authenticate(tokens.generateRefreshToken(user)));
        assertNull(authenticate(provider(OTHER_SECRET).generateToken(user)));
        assertNull(authenticate("not-a-token"));
        assertNull(authenticate("mock-token-1"));
    }

    @Test
    void refreshTokenDoesNotCarryProfileClaims() {
        var claims = tokens.getClaims(tokens.generateRefreshToken(user("RESIDENT", 7L)));
        assertNull(claims.get(JwtTokenProvider.COMMUNITY_CLAIM));
        assertNull(claims.get(JwtTokenProvider.NAME_CLAIM));
        assertNull(claims.get(JwtTokenProvider.FLAT_CLAIM));
    }

    @Test
    void callerWithoutACommunityIsRefusedCommunityWork() throws Exception {
        UserPrincipal principal = authenticate(tokens.generateToken(user("RESIDENT", null)));
        assertNull(principal.getCommunityId());
        assertThrows(UnauthorizedActionException.class,
                () -> TenantAccessGuard.resolveCommunityId(principal, null));
        assertFalse(TenantAccessGuard.inSameCommunity(principal, null));
    }

    @Test
    void onlySuperAdminMayNameAnotherCommunity() throws Exception {
        UserPrincipal admin = authenticate(tokens.generateToken(user("ADMIN", 7L)));
        assertEquals(7L, TenantAccessGuard.resolveCommunityId(admin, 7L));
        assertThrows(UnauthorizedActionException.class, () -> TenantAccessGuard.resolveCommunityId(admin, 8L));
        assertThrows(UnauthorizedActionException.class, () -> TenantAccessGuard.assertManagerOf(admin, 8L));

        UserPrincipal superAdmin = authenticate(tokens.generateToken(user("SUPER_ADMIN", 7L)));
        assertEquals(8L, TenantAccessGuard.resolveCommunityId(superAdmin, 8L));
        assertThrows(UnauthorizedActionException.class, () -> TenantAccessGuard.assertMember(superAdmin, 8L));
    }

    @Test
    void flatLabelIsTheSameHoweverTheHomeWasEntered() {
        assertEquals("B-402", label("B", null, "402"));
        assertEquals("B-402", label(" b ", null, " b-402"));
        assertEquals("TOWER A-402", label(null, "Tower  A", "402"));
        assertEquals("402", label(null, null, "402"));
        assertNull(label("B", null, " "));
    }

    private static String label(String block, String tower, String flat) {
        return JwtTokenProvider.flatLabel(AppUser.builder().block(block).tower(tower).flatNo(flat).build());
    }

    private UserPrincipal authenticate(String token) throws Exception {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        new TokenClaimsAuthenticationFilter(tokens)
                .doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : (UserPrincipal) authentication.getPrincipal();
    }

    private static AppUser user(String role, Long communityId) {
        return AppUser.builder().id(42L).email("asha@x.test").fullName("Asha Rao").role(role)
                .block("B").flatNo("402")
                .community(communityId == null ? null : Community.builder().id(communityId).build())
                .build();
    }

    private static JwtTokenProvider provider(String secret) {
        return new JwtTokenProvider(new JwtKeyStore(secret, "k1", null), 900000, 604800000, "mana-community");
    }
}
