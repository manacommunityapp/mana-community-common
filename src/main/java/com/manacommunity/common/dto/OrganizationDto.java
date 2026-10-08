package com.manacommunity.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Shared DTO for Organization domain across microservices.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String name;
    private String code;
    private String businessRegistrationNo;
    private String contactEmail;
    private String contactPhone;
    private String tier;
    private Boolean active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
