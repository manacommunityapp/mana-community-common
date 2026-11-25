package com.manacommunity.common.workflow;

/**
 * Standard lifecycle actions for reusable workflow approvals and escalations.
 */
public enum ApprovalAction {
    SUBMIT,
    APPROVE,
    REJECT,
    REQUEST_CHANGES,
    ESCALATE,
    TIMEOUT,
    CANCEL
}
