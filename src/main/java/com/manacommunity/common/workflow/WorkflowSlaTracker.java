package com.manacommunity.common.workflow;

import lombok.Builder;
import lombok.Data;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Reusable SLA tracker for multi-stage workflows across Helpdesk, Vendor, Finance, and Emergency.
 */
public class WorkflowSlaTracker {

    public enum SlaStatus {
        ON_TRACK,
        WARNING_75,
        WARNING_90,
        BREACHED
    }

    @Data
    @Builder
    public static class SlaEvaluation {
        private SlaStatus status;
        private double percentConsumed;
        private Duration remainingTime;
        private boolean isBreached;
        private String recommendation;
    }

    public static SlaEvaluation evaluate(LocalDateTime startedAt, LocalDateTime deadline, LocalDateTime now) {
        if (startedAt == null || deadline == null) {
            return SlaEvaluation.builder()
                    .status(SlaStatus.ON_TRACK)
                    .percentConsumed(0.0)
                    .remainingTime(Duration.ZERO)
                    .isBreached(false)
                    .recommendation("No deadline configured")
                    .build();
        }

        LocalDateTime evaluationTime = now != null ? now : LocalDateTime.now();
        Duration totalDuration = Duration.between(startedAt, deadline);
        if (totalDuration.isZero() || totalDuration.isNegative()) {
            return SlaEvaluation.builder()
                    .status(SlaStatus.BREACHED)
                    .percentConsumed(100.0)
                    .remainingTime(Duration.ZERO)
                    .isBreached(true)
                    .recommendation("Immediate escalation required: Invalid or expired duration")
                    .build();
        }

        Duration elapsed = Duration.between(startedAt, evaluationTime);
        double percent = ((double) elapsed.toMillis() / (double) totalDuration.toMillis()) * 100.0;
        Duration remaining = Duration.between(evaluationTime, deadline);

        if (percent >= 100.0 || evaluationTime.isAfter(deadline)) {
            return SlaEvaluation.builder()
                    .status(SlaStatus.BREACHED)
                    .percentConsumed(Math.max(100.0, percent))
                    .remainingTime(Duration.ZERO)
                    .isBreached(true)
                    .recommendation("ESCALATE_TO_ADMIN: SLA breached")
                    .build();
        } else if (percent >= 90.0) {
            return SlaEvaluation.builder()
                    .status(SlaStatus.WARNING_90)
                    .percentConsumed(percent)
                    .remainingTime(remaining)
                    .isBreached(false)
                    .recommendation("ESCALATE_TO_SUPERVISOR: 90% SLA consumed")
                    .build();
        } else if (percent >= 75.0) {
            return SlaEvaluation.builder()
                    .status(SlaStatus.WARNING_75)
                    .percentConsumed(percent)
                    .remainingTime(remaining)
                    .isBreached(false)
                    .recommendation("REMIND_ASSIGNEE: 75% SLA consumed")
                    .build();
        } else {
            return SlaEvaluation.builder()
                    .status(SlaStatus.ON_TRACK)
                    .percentConsumed(Math.max(0.0, percent))
                    .remainingTime(remaining)
                    .isBreached(false)
                    .recommendation("NORMAL: Within acceptable operational limits")
                    .build();
        }
    }
}
