package com.manacommunity.common.model;

import com.manacommunity.common.tenant.TenantContext;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import lombok.Getter;
import lombok.Setter;

/**
 * Base mapped superclass for all multi-tenant entities requiring explicit
 * Organization and Community scoping.
 *
 * Automatically populates organizationId and communityId from TenantContext
 * on persist if not explicitly set.
 */
@MappedSuperclass
@Getter
@Setter
public abstract class TenantBaseEntity extends BaseAuditEntity {

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "community_id", nullable = false)
    private Long communityId;

    @PrePersist
    public void populateTenantContext() {
        if (this.organizationId == null) {
            this.organizationId = TenantContext.getOrganizationId();
        }
        if (this.communityId == null) {
            this.communityId = TenantContext.getCommunityId();
        }
    }
}
