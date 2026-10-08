package com.manacommunity.common.tenant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Thread-local holder for hierarchical tenancy context across the Mana platform:
 * Platform ➔ Organization ➔ Community (➔ Property / User).
 *
 * Implements AutoCloseable for safe scoped execution in try-with-resources blocks.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TenantContext implements AutoCloseable {

    public static final Long DEFAULT_ORG_ID = 1L;
    public static final String DEFAULT_SCHEMA = "manacommunity";

    private Long organizationId;
    private Long communityId;
    private Long propertyId;
    private Long userId;
    private String schema;

    private static final InheritableThreadLocal<TenantContext> CURRENT_CONTEXT = new InheritableThreadLocal<>();

    public static void setContext(TenantContext context) {
        CURRENT_CONTEXT.set(context);
    }

    public static TenantContext getContext() {
        TenantContext ctx = CURRENT_CONTEXT.get();
        if (ctx == null) {
            ctx = TenantContext.builder()
                    .organizationId(DEFAULT_ORG_ID)
                    .schema(DEFAULT_SCHEMA)
                    .build();
            CURRENT_CONTEXT.set(ctx);
        }
        return ctx;
    }

    public static Long getOrganizationId() {
        TenantContext ctx = CURRENT_CONTEXT.get();
        return (ctx != null && ctx.organizationId != null) ? ctx.organizationId : DEFAULT_ORG_ID;
    }

    public static Long getCommunityId() {
        TenantContext ctx = CURRENT_CONTEXT.get();
        return ctx != null ? ctx.communityId : null;
    }

    public static Long getPropertyId() {
        TenantContext ctx = CURRENT_CONTEXT.get();
        return ctx != null ? ctx.propertyId : null;
    }

    public static Long getUserId() {
        TenantContext ctx = CURRENT_CONTEXT.get();
        return ctx != null ? ctx.userId : null;
    }

    public static void setTenant(Long organizationId, Long communityId) {
        TenantContext ctx = getContext();
        ctx.setOrganizationId(organizationId != null ? organizationId : DEFAULT_ORG_ID);
        ctx.setCommunityId(communityId);
    }

    /**
     * Backward-compatible schema/tenant identifier for Hibernate multi-tenancy resolvers.
     */
    public static String getTenantId() {
        TenantContext ctx = CURRENT_CONTEXT.get();
        if (ctx != null) {
            if (ctx.communityId != null) {
                return "community_" + ctx.communityId;
            }
            if (ctx.schema != null && !ctx.schema.isBlank()) {
                return ctx.schema;
            }
        }
        return DEFAULT_SCHEMA;
    }

    /**
     * Backward-compatible setter for legacy "community_X" or custom schema strings.
     */
    public static void setTenantId(String tenantId) {
        TenantContext ctx = getContext();
        if (tenantId == null || tenantId.isBlank()) {
            ctx.setSchema(DEFAULT_SCHEMA);
            return;
        }

        String trimmed = tenantId.trim().toLowerCase();
        if (trimmed.startsWith("community_")) {
            try {
                Long cId = Long.parseLong(trimmed.substring(10));
                ctx.setCommunityId(cId);
            } catch (NumberFormatException ignored) {}
        }
        ctx.setSchema(trimmed);
    }

    public static void clear() {
        CURRENT_CONTEXT.remove();
    }

    @Override
    public void close() {
        clear();
    }
}
