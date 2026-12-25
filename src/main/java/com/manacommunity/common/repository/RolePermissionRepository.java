package com.manacommunity.common.repository;

import com.manacommunity.common.model.RolePermission;
import com.manacommunity.common.user.model.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Repository
public interface RolePermissionRepository extends JpaRepository<RolePermission, Long> {

    /**
     * What a role may do in a society: the society's own settings for the role when it has any, otherwise the
     * global ones. Rows with a user are personal grants; they carry the role's name too, so they must be left out.
     */
    @Query("""
            SELECT DISTINCT rp.permissionKey FROM RolePermission rp LEFT JOIN rp.roleEntity r
            WHERE rp.user IS NULL AND UPPER(rp.role) = UPPER(:role)
              AND (r.communityId = :communityId
                OR ((r.id IS NULL OR r.communityId IS NULL) AND NOT EXISTS (
                    SELECT 1 FROM RolePermission own
                    WHERE own.user IS NULL AND UPPER(own.role) = UPPER(:role)
                      AND own.roleEntity.communityId = :communityId)))""")
    List<String> findPermissionKeysForRole(@Param("role") String role, @Param("communityId") Long communityId);

    /**
     * Everything the person may do in the society they are in now: their personal grants when they have any,
     * otherwise what their roles allow there. Personal grants, like roles, stay in the society they were given in.
     */
    default Set<String> effectivePermissionKeys(AppUser user) {
        Long communityId = user.getCommunity() == null ? null : user.getCommunity().getId();
        Set<String> keys = new LinkedHashSet<>();
        if (!user.isAwayFrom(communityId) || user.hasRole("SUPER_ADMIN")) {
            findByUserId(user.getId()).forEach(grant -> keys.add(grant.getPermissionKey()));
        }
        if (keys.isEmpty()) {
            user.getRoleNames().forEach(role -> keys.addAll(findPermissionKeysForRole(role, communityId)));
        }
        return keys;
    }

    /** The global settings of a role, without personal grants. Prefer {@link #findPermissionKeysForRole}. */
    @Query("""
            SELECT rp FROM RolePermission rp LEFT JOIN rp.roleEntity r
            WHERE rp.user IS NULL AND UPPER(rp.role) = UPPER(:role) AND (r.id IS NULL OR r.communityId IS NULL)""")
    List<RolePermission> findByRoleIgnoreCase(@Param("role") String role);

    void deleteByRoleIgnoreCase(String role);

    void deleteByRoleIgnoreCaseAndUserId(String role, Long userId);

    List<RolePermission> findByUserId(Long userId);

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM RolePermission rp WHERE rp.user.id = :userId")
    void deleteByUserId(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM RolePermission rp WHERE rp.roleEntity.id = :roleId AND rp.user IS NULL")
    void deleteByRoleEntityIdAndUserIsNull(@Param("roleId") Long roleId);
}
