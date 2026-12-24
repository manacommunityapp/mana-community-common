package com.manacommunity.common.security;

import com.manacommunity.common.model.Community;
import com.manacommunity.common.model.Role;
import com.manacommunity.common.model.RolePermission;
import com.manacommunity.common.repository.RolePermissionRepository;
import com.manacommunity.common.user.model.AppUser;
import com.manacommunity.common.user.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;

/** Signs people in through the real filter against a real database, and looks at what they may do. */
@DataJpaTest
class RolePermissionScopeTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan({"com.manacommunity.common.model", "com.manacommunity.common.user.model"})
    @EnableJpaRepositories({"com.manacommunity.common.repository", "com.manacommunity.common.user.repository"})
    static class Library {
    }

    private static final String KEY = "Manage Parking";

    @Autowired RolePermissionRepository rolePermissions;
    @Autowired AppUserRepository users;
    @Autowired TestEntityManager em;

    private final JwtTokenProvider tokens = new JwtTokenProvider(
            new JwtKeyStore("test-secret-that-is-at-least-32-characters-long", "k1", null), 900000, 604800000, "mana-community");
    private JwtAuthenticationFilter filter;
    private Community own;
    private AppUser member, neighbour, outsider;

    @BeforeEach
    void people() {
        filter = new JwtAuthenticationFilter(tokens, users, rolePermissions, new MockEnvironment());
        own = em.persist(Community.builder().name("Own").type("APARTMENT").active(true).build());
        Community other = em.persist(Community.builder().name("Other").type("APARTMENT").active(true).build());
        member = user("member", own);
        neighbour = user("neighbour", own);
        outsider = user("outsider", other);
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aPersonalGrantReachesOnlyThatPerson() throws Exception {
        em.persist(RolePermission.builder().role("MEMBER").user(member).permissionKey(KEY).build());
        assertThat(allowed(member)).isTrue();
        assertThat(allowed(neighbour)).isFalse();
        assertThat(allowed(outsider)).isFalse();
        assertThat(rolePermissions.findByRoleIgnoreCase("member")).isEmpty();
    }

    @Test
    void aSocietysRoleSettingsReplaceTheGlobalOnesInThatSocietyOnly() throws Exception {
        grant(null, KEY);
        assertThat(allowed(neighbour)).isTrue();
        assertThat(allowed(outsider)).isTrue();

        grant(own.getId(), "Something Else");
        assertThat(allowed(neighbour)).isFalse();
        assertThat(allowed(outsider)).isTrue();
        assertThat(rolePermissions.findByRoleIgnoreCase("member")).extracting(RolePermission::getPermissionKey)
                .containsExactly(KEY);
    }

    private boolean allowed(AppUser user) throws Exception {
        em.flush();
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/anything");
        request.addHeader("Authorization", "Bearer " + tokens.generateToken(user));
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(a -> KEY.equals(a.getAuthority()));
    }

    private void grant(Long communityId, String key) {
        Role role = em.persist(Role.builder().name("MEMBER").communityId(communityId).permissions(new HashSet<>()).build());
        em.persist(RolePermission.builder().role("MEMBER").roleEntity(role).permissionKey(key).build());
    }

    private AppUser user(String name, Community community) {
        return em.persist(AppUser.builder().email(name + "@example.test").fullName(name).phone(name).passwordHash("x")
                .dateOfBirth(LocalDate.of(1990, 1, 1)).gender("OTHER").role("MEMBER").community(community).build());
    }
}
