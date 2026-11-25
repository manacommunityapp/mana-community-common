package com.manacommunity.common.user.model;

import com.manacommunity.common.model.Community;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents a menu item in the dynamic, role-driven navigation system.
 * Menu items can be nested (parent/children) and are scoped to a community
 * or global (community IS NULL → shown in every community).
 */
@Entity
@Table(
    name = "menu_items",
    uniqueConstraints = @UniqueConstraint(name = "uq_menu_key_community", columnNames = {"menu_key", "community_id"}),
    indexes = {
        @Index(name = "idx_menu_community", columnList = "community_id"),
        @Index(name = "idx_menu_parent", columnList = "parent_id"),
        @Index(name = "idx_menu_sort", columnList = "sort_order")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"parent", "children", "community"})
public class MenuItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    /** Stable identifier used in permission checks (e.g. "SPORTS", "MARKETPLACE"). */
    @Column(name = "menu_key", nullable = false, length = 60)
    private String menuKey;

    public String getPermissionKey() { return menuKey; }
    public void setPermissionKey(String key) { this.menuKey = key; }

    @Column(name = "menu_label", nullable = false, length = 100)
    private String menuLabel;

    public String getLabel() { return menuLabel; }
    public void setLabel(String label) { this.menuLabel = label; }

    @Column(length = 60)
    private String icon;

    @Column(length = 200)
    private String route;

    public String getRoutePath() { return route; }
    public void setRoutePath(String path) { this.route = path; }

    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private Integer sortOrder = 0;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private MenuItem parent;

    @OneToMany(mappedBy = "parent", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<MenuItem> children = new ArrayList<>();

    /**
     * NULL = global menu item visible in all communities.
     * Non-null = scoped to this community only.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "community_id")
    private Community community;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() { createdAt = updatedAt = LocalDateTime.now(); }

    @PreUpdate
    void onUpdate() { updatedAt = LocalDateTime.now(); }

    public static class MenuItemBuilder {
        public MenuItemBuilder label(String label) {
            this.menuLabel = label;
            return this;
        }

        public MenuItemBuilder routePath(String routePath) {
            this.route = routePath;
            return this;
        }

        public MenuItemBuilder permissionKey(String permissionKey) {
            if (permissionKey != null && !permissionKey.isBlank()) {
                this.menuKey = permissionKey;
            }
            return this;
        }
    }
}
