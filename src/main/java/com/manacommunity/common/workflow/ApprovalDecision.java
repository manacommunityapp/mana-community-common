package com.manacommunity.common.workflow;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Standard payload for workflow approval requests, reviews, and signoffs.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApprovalDecision {
    private String workflowId;
    private String entityType;
    private Long entityId;
    private Integer stepNumber;
    private Long approverId;
    private String approverName;
    private String approverRole;
    private ApprovalAction action;
    private String comments;
    private LocalDateTime timestamp;
}
