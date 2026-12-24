package com.manacommunity.common.security;

import com.manacommunity.common.model.Community;
import com.manacommunity.common.user.model.AppUser;
import com.manacommunity.common.user.security.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Authenticates from the access token alone, for services whose database has no {@code app_user}.
 *
 * <p>Services on the shared database should use {@link JwtAuthenticationFilter}, which re-reads
 * the user on every request. Here a role change, a community switch or a deactivation only takes
 * effect when the current access token expires, and permission keys are not available: authorise
 * on roles.</p>
 *
 * <p>Not a {@code @Component}: a service opts in by building it in its security configuration.</p>
 */
@Slf4j
public class TokenClaimsAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;

    public TokenClaimsAuthenticationFilter(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            UserPrincipal principal = principalFrom(header.substring(BEARER.length()).trim());
            if (principal != null) {
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }
        filterChain.doFilter(request, response);
    }

    /** The caller, or null (unauthenticated) for anything but a complete, valid access token. */
    private UserPrincipal principalFrom(String token) {
        try {
            Claims claims = jwtTokenProvider.getClaims(token);
            if (!JwtTokenProvider.TYPE_ACCESS.equals(claims.get(JwtTokenProvider.TYPE_CLAIM))) {
                return null;
            }
            Long userId = asLong(claims.get("uid"));
            Object role = claims.get("role");
            if (userId == null || role == null || role.toString().isBlank()) {
                return null;
            }
            Long communityId = asLong(claims.get(JwtTokenProvider.COMMUNITY_CLAIM));
            AppUser user = AppUser.builder()
                    .id(userId)
                    .email(claims.getSubject())
                    .role(role.toString())
                    .fullName(asText(claims.get(JwtTokenProvider.NAME_CLAIM)))
                    .flatNo(asText(claims.get(JwtTokenProvider.FLAT_CLAIM)))
                    .community(communityId == null ? null : Community.builder().id(communityId).build())
                    .build();
            return new UserPrincipal(userId, claims.getSubject(), null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + role.toString().toUpperCase(Locale.ROOT))), user);
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Access token rejected: {}", ex.getMessage());
            return null;
        }
    }

    private static Long asLong(Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }

    private static String asText(Object value) {
        return value == null ? null : value.toString();
    }
}
