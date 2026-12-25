package com.manacommunity.common.user.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/**
 * A role's name and society, read-only. {@link com.manacommunity.common.model.Role} loads all of the role's
 * permissions with it, which is too much for something read with every signed-in person.
 */
@Entity
@Immutable
@Table(name = "roles")
@Getter
@NoArgsConstructor
public class RoleName {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    /** The society the role belongs to; empty for a role shared by all societies. */
    @Column(name = "community_id")
    private Long communityId;
}
