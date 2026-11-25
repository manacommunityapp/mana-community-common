package com.manacommunity.common.workflow;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class WorkflowSlaTrackerTest {

    @Test
    @DisplayName("Evaluate SLA: On Track (under 75% consumed)")
    void testEvaluate_OnTrack() {
        LocalDateTime start = LocalDateTime.now().minusMinutes(30);
        LocalDateTime deadline = LocalDateTime.now().plusMinutes(70);
        LocalDateTime now = LocalDateTime.now();

        WorkflowSlaTracker.SlaEvaluation eval = WorkflowSlaTracker.evaluate(start, deadline, now);
        assertEquals(WorkflowSlaTracker.SlaStatus.ON_TRACK, eval.getStatus());
        assertFalse(eval.isBreached());
        assertTrue(eval.getPercentConsumed() < 75.0);
    }

    @Test
    @DisplayName("Evaluate SLA: Warning 75% threshold")
    void testEvaluate_Warning75() {
        LocalDateTime start = LocalDateTime.now().minusMinutes(80);
        LocalDateTime deadline = LocalDateTime.now().plusMinutes(20);
        LocalDateTime now = LocalDateTime.now();

        WorkflowSlaTracker.SlaEvaluation eval = WorkflowSlaTracker.evaluate(start, deadline, now);
        assertEquals(WorkflowSlaTracker.SlaStatus.WARNING_75, eval.getStatus());
        assertFalse(eval.isBreached());
        assertTrue(eval.getRecommendation().contains("REMIND_ASSIGNEE"));
    }

    @Test
    @DisplayName("Evaluate SLA: Warning 90% threshold")
    void testEvaluate_Warning90() {
        LocalDateTime start = LocalDateTime.now().minusMinutes(95);
        LocalDateTime deadline = LocalDateTime.now().plusMinutes(5);
        LocalDateTime now = LocalDateTime.now();

        WorkflowSlaTracker.SlaEvaluation eval = WorkflowSlaTracker.evaluate(start, deadline, now);
        assertEquals(WorkflowSlaTracker.SlaStatus.WARNING_90, eval.getStatus());
        assertFalse(eval.isBreached());
        assertTrue(eval.getRecommendation().contains("ESCALATE_TO_SUPERVISOR"));
    }

    @Test
    @DisplayName("Evaluate SLA: Breached (100% or overdue)")
    void testEvaluate_Breached() {
        LocalDateTime start = LocalDateTime.now().minusMinutes(120);
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(10);
        LocalDateTime now = LocalDateTime.now();

        WorkflowSlaTracker.SlaEvaluation eval = WorkflowSlaTracker.evaluate(start, deadline, now);
        assertEquals(WorkflowSlaTracker.SlaStatus.BREACHED, eval.getStatus());
        assertTrue(eval.isBreached());
        assertTrue(eval.getPercentConsumed() >= 100.0);
        assertTrue(eval.getRecommendation().contains("ESCALATE_TO_ADMIN"));
    }
}
