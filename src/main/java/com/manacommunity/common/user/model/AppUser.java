package com.manacommunity.common.user.model;

import com.manacommunity.common.model.Community;

import com.manacommunity.common.model.Role;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;

import org.hibernate.annotations.BatchSize;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * BUG FIX: AppUser was an empty stub class.
 * Now fully mapped to the app_user table in the DB schema.
 * - Uses BIGSERIAL PK (Long + IDENTITY strategy)
 * - Includes all required fields: dateOfBirth, gender, role, kyc_status,
 *   govt_id_type, govt_id_number, community FK, is_active, updated_at
 * - @PrePersist / @PreUpdate hooks for audit timestamps
 */
@Entity
@Table(name = "app_user")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"roleEntity", "community", "heldRoles"})
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, unique = true, length = 120)
    private String email;

    @Column(nullable = false, unique = true, length = 15)
    private String phone;

    // Sensitive: never serialise out (login/registration set it via DTOs, never via AppUser JSON).
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Column(nullable = false, length = 10)
    private String gender; // MALE, FEMALE, OTHER

    // TEXT (not varchar(255)): the admin create-user form can upload a photo as
    // an inline base64 data-URI, which overflows 255 chars (SQLSTATE 22001).
    @Column(name = "profile_pic_url", columnDefinition = "TEXT")
    private String profilePicUrl;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String role = "MEMBER"; // ADMIN, MEMBER, VENDOR

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "role_id")
    private Role roleEntity;

    @Column(name = "kyc_status", nullable = false, length = 20)
    @Builder.Default
    private String kycStatus = "PENDING"; // PENDING, VERIFIED, REJECTED

    @Column(name = "govt_id_type", length = 20)
    private String govtIdType; // AADHAAR, VOTER_ID, DRIVING_LICENCE

    @JsonIgnore
    @Convert(converter = com.manacommunity.common.security.FieldEncryptionConverter.class)
    @Column(name = "govt_id_number", length = 255)
    private String govtIdNumber;

    @Column(name = "mfa_enabled")
    @Builder.Default
    private Boolean mfaEnabled = false;

    @JsonIgnore
    @Convert(converter = com.manacommunity.common.security.FieldEncryptionConverter.class)
    @Column(name = "mfa_secret", length = 255)
    private String mfaSecret;

    @JsonIgnore
    @Column(name = "mfa_backup_codes", columnDefinition = "TEXT")
    private String mfaBackupCodes; // comma-separated SHA-256 hashes

    @Column(name = "flat_no", length = 20)
    private String flatNo;

    @Column(name = "block", length = 20)
    private String block;

    // ── Additional profile fields captured by the admin create-user form ──
    @Column(name = "employee_id", length = 50)
    private String employeeId; // external Resident/Employee ID (e.g. RES-9021)

    @Column(name = "tower", length = 30)
    private String tower;

    @Column(name = "resident_type", length = 30)
    private String residentType; // Resident, Non-Resident, Guest

    @Column(name = "occupancy_status", length = 30)
    private String occupancyStatus; // Owner, Tenant, Staff

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "community_id")
    private Community community;

    /**
     * The society the account's roles are held in. Switching society rewrites {@link #community}, so without this
     * the roles would move with it. Empty until the first switch: they belong to the current society.
     */
    @JsonIgnore
    @Column(name = "role_community_id")
    private Long roleCommunityId;

    /** Every role given to the account, with the society it was given in. Written by the monolith, only read here. */
    @JsonIgnore
    @OneToMany(mappedBy = "user", fetch = FetchType.EAGER)
    @BatchSize(size = 100)
    @Builder.Default
    private Set<HeldRole> heldRoles = new HashSet<>();

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    // ── Notification channel preferences (set from the create-user form) ──
    @Column(name = "notify_email")
    @Builder.Default
    private Boolean notifyEmail = true;

    @Column(name = "notify_sms")
    @Builder.Default
    private Boolean notifySms = false;

    @Column(name = "notify_whatsapp")
    @Builder.Default
    private Boolean notifyWhatsapp = true;

    @Column(name = "notify_push")
    @Builder.Default
    private Boolean notifyPush = true;

    // ── Brute-force lockout (stateless session security) ──────────────────
    // Consecutive failed logins; reset to 0 on a successful login.
    @Column(name = "failed_login_attempts", nullable = false)
    @Builder.Default
    private Integer failedLoginAttempts = 0;

    // When set and in the future, login is refused until this instant.
    @Column(name = "locked_until")
    private LocalDateTime lockedUntil;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public String getUsername() {
        return email != null ? email : fullName;
    }

    // getRole(), getRoleNames() and hasRole() answer for the society the account is in now, by the same rule as the
    // monolith's AppUser. The stored role string is left alone, so nothing is lost by switching away and back.

    /** Roles that mean the same in every society an account can enter. */
    private static final Set<String> HELD_ANYWHERE =
            Set.of("SUPER_ADMIN", "ROLE_SUPER_ADMIN", "USER", "MEMBER", "RESIDENT");

    /** The account's roles that apply in the current society, comma-separated. */
    public String getRole() {
        return rolesIn(currentCommunityId());
    }

    /** {@link #getRole()} one by one, in capitals and without a {@code ROLE_} prefix. */
    @JsonIgnore
    public List<String> getRoleNames() {
        return split(getRole());
    }

    public boolean hasRole(String roleName) {
        return roleName != null && getRoleNames().contains(withoutPrefix(roleName));
    }

    /** The society the account's roles are held in. */
    public Long roleCommunity() {
        return roleCommunityId != null ? roleCommunityId : currentCommunityId();
    }

    /** Whether {@code communityId} is a society other than the one the account's roles are held in. */
    public boolean isAwayFrom(Long communityId) {
        Long heldIn = roleCommunity();
        return heldIn != null && communityId != null && !heldIn.equals(communityId);
    }

    /** The account's roles that apply in {@code communityId}, comma-separated. */
    public String rolesIn(Long communityId) {
        if (role == null || !isAwayFrom(communityId)) {
            return role;
        }
        Set<String> applicable = new LinkedHashSet<>();
        Arrays.stream(role.split(",")).map(String::trim)
                .filter(name -> HELD_ANYWHERE.contains(name.toUpperCase(Locale.ROOT)))
                .forEach(applicable::add);
        if (heldRoles != null) {
            heldRoles.stream().map(HeldRole::getRole)
                    .filter(held -> held.getName() != null && communityId.equals(held.getCommunityId()))
                    .forEach(held -> applicable.add(held.getName()));
        }
        return applicable.isEmpty() ? "USER" : String.join(", ", applicable);
    }

    /** Call before moving the account to another society, so that its roles stay where they are. */
    public void rememberRoleCommunity() {
        if (roleCommunityId == null) {
            roleCommunityId = currentCommunityId();
        }
    }

    private Long currentCommunityId() {
        return community != null ? community.getId() : null;
    }

    private static List<String> split(String roles) {
        return roles == null ? List.of() : Arrays.stream(roles.split(","))
                .map(AppUser::withoutPrefix).filter(name -> !name.isEmpty()).distinct().toList();
    }

    private static String withoutPrefix(String roleName) {
        String name = roleName.trim().toUpperCase(Locale.ROOT);
        return name.startsWith("ROLE_") ? name.substring("ROLE_".length()) : name;
    }
}
