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
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A role belongs to the society it was given in, also after the person has switched to another one. */
@DataJpaTest
@ContextConfiguration(classes = RolePermissionScopeTest.Library.class)
class RoleSocietyTest {

    @Autowired RolePermissionRepository rolePermissions;
    @Autowired AppUserRepository users;
    @Autowired TestEntityManager em;

    private final JwtTokenProvider tokens = new JwtTokenProvider(
            new JwtKeyStore("test-secret-that-is-at-least-32-characters-long", "k1", null), 900000, 604800000, "mana-community");
    private Community home, elsewhere;

    @BeforeEach
    void societies() {
        home = em.persist(Community.builder().name("Home").type("APARTMENT").active(true).build());
        elsewhere = em.persist(Community.builder().name("Elsewhere").type("APARTMENT").active(true).build());
        role("ADMIN", null, "Manage Parking");
        role("MEMBER", null, "View Parking");
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aManagersRoleStaysInTheSocietyItWasGivenIn() throws Exception {
        AppUser manager = user("ADMIN, MEMBER");
        assertThat(rights(manager)).containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_MEMBER", "Manage Parking", "View Parking");

        switchTo(manager, elsewhere);
        assertThat(rights(manager)).containsExactlyInAnyOrder("ROLE_MEMBER", "View Parking");
        assertThat(tokens.getClaims(tokens.generateToken(users.findById(manager.getId()).orElseThrow())).get("role"))
                .isEqualTo("MEMBER");

        switchTo(manager, home);
        assertThat(rights(manager)).contains("ROLE_ADMIN", "Manage Parking");
    }

    @Test
    void aManagerWithNoOtherRoleIsAnOrdinaryUserElsewhere() throws Exception {
        AppUser manager = user("ADMIN");
        switchTo(manager, elsewhere);
        assertThat(rights(manager)).containsExactly("ROLE_USER");
    }

    @Test
    void aPersonalGrantStaysInTheSocietyItWasGivenIn() throws Exception {
        AppUser member = user("MEMBER");
        em.persist(RolePermission.builder().role("MEMBER").user(member).permissionKey("Open Gate").build());
        assertThat(rights(member)).containsExactlyInAnyOrder("ROLE_MEMBER", "Open Gate");

        switchTo(member, elsewhere);
        assertThat(rights(member)).containsExactlyInAnyOrder("ROLE_MEMBER", "View Parking");
    }

    @Test
    void aRoleGivenInTheOtherSocietyAppliesThere() throws Exception {
        AppUser person = user("ADMIN, GUARD");
        give(person, role("ADMIN", home.getId()));
        give(person, role("GUARD", elsewhere.getId(), "Open Gate"));
        switchTo(person, elsewhere);
        assertThat(rights(person)).containsExactlyInAnyOrder("ROLE_GUARD", "Open Gate");
    }

    @Test
    void aPlatformAdminIsOneEverywhere() throws Exception {
        AppUser admin = user("SUPER_ADMIN");
        em.persist(RolePermission.builder().role("SUPER_ADMIN").user(admin).permissionKey("Everything").build());
        switchTo(admin, elsewhere);
        assertThat(rights(admin)).containsExactlyInAnyOrder("ROLE_SUPER_ADMIN", "Everything");
    }

    @Test
    void savingAnAccountElsewhereKeepsItsStoredRoles() {
        AppUser person = user("ADMIN");
        give(person, role("ADMIN", home.getId()));
        switchTo(person, elsewhere);
        AppUser loaded = users.findById(person.getId()).orElseThrow();
        loaded.setFullName("New Name");
        users.saveAndFlush(loaded);
        assertThat(em.getEntityManager().createNativeQuery("SELECT role FROM app_user WHERE id = " + person.getId())
                .getSingleResult()).isEqualTo("ADMIN");
        assertThat(em.getEntityManager().createNativeQuery("SELECT role_id FROM app_user_roles").getResultList()).hasSize(1);
    }

    private List<String> rights(AppUser user) throws Exception {
        em.flush();
        em.clear();
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/anything");
        request.addHeader("Authorization", "Bearer " + tokens.generateToken(user));
        new JwtAuthenticationFilter(tokens, users, rolePermissions, new MockEnvironment())
                .doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).toList();
    }

    /** As the monolith does it. */
    private void switchTo(AppUser user, Community society) {
        AppUser stored = users.findById(user.getId()).orElseThrow();
        stored.rememberRoleCommunity();
        stored.setCommunity(society);
        em.flush();
        em.clear();
    }

    private void give(AppUser user, Role role) {
        em.flush();
        em.getEntityManager().createNativeQuery("INSERT INTO app_user_roles (user_id, role_id) VALUES (?, ?)")
                .setParameter(1, user.getId()).setParameter(2, role.getId()).executeUpdate();
    }

    private Role role(String name, Long communityId, String... keys) {
        Role role = em.persist(Role.builder().name(name).communityId(communityId).permissions(new HashSet<>()).build());
        for (String key : keys) {
            em.persist(RolePermission.builder().role(name).roleEntity(role).permissionKey(key).build());
        }
        return role;
    }

    private AppUser user(String roles) {
        return em.persist(AppUser.builder().email("p@example.test").fullName("P").phone("1").passwordHash("x")
                .dateOfBirth(LocalDate.of(1990, 1, 1)).gender("OTHER").role(roles).community(home).build());
    }
}
