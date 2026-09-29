package com.manacommunity.common.enums;

import com.manacommunity.common.model.Community;

/**
 * The set of transactional emails this application sends.
 */
public enum EmailTemplate {

    REGISTRATION_RECEIVED("registration-received", "We received your registration", EmailCategory.REGISTRATION,
            new Trigger("Sports -> Register", true,
                    "A player submits a registration for an event that requires admin approval; the entry lands PENDING.")),

    REGISTRATION_CONFIRMED("registration-confirmed", "You're confirmed!", EmailCategory.REGISTRATION,
            new Trigger("Sports -> Register", true,
                    "The registration auto-confirms or an admin confirms a PENDING entry.")),

    REGISTRATION_REJECTED("registration-rejected", "Update on your registration", EmailCategory.REGISTRATION,
            new Trigger("Sports -> Admin", true,
                    "An admin rejects a pending registration, optionally with a reason.")),

    SCHEDULE_PUBLISHED("schedule-published", "Match schedule is live", EmailCategory.TOURNAMENT,
            new Trigger("Sports -> Schedule", true,
                    "An admin publishes the match schedule/fixtures for a tournament.")),

    MATCH_REMINDER("match-reminder", "Your match starts soon", EmailCategory.MATCH,
            new Trigger("Sports -> Schedule", true,
                    "Automatic background job — fires shortly before a published match's scheduled start.")),

    WINNER_NOTIFICATION("winner-notification", "You won your match! 🎉", EmailCategory.MATCH,
            new Trigger("Sports -> Schedule", true,
                    "An admin records a completed match result; the winning side's players are emailed automatically.")),

    TOURNAMENT_COMPLETION("tournament-completion", "Tournament results are in", EmailCategory.TOURNAMENT,
            new Trigger("Sports -> Schedule", true,
                    "Fires automatically to all confirmed participants once the FINAL round's result is recorded.")),

    PRIZE_DISTRIBUTION("prize-distribution", "Prize distribution details", EmailCategory.PRIZE,
            new Trigger(null, false,
                    "Defined for a future prize-ceremony flow.")),

    TOURNAMENT_OPEN("tournament-open", "Registration is now open!", EmailCategory.TOURNAMENT,
            new Trigger("Sports -> Admin", true,
                    "An admin notifies registration is open.")),

    TOURNAMENT_ANNOUNCEMENT("tournament-announcement", "Tournament announcement", EmailCategory.ANNOUNCEMENT,
            new Trigger("Sports -> Admin", true,
                    "Default template for free-form tournament announcements.")),

    EMAIL_OTP("email-otp", "Your verification code", EmailCategory.AUTH,
            new Trigger("Sports -> Register", true,
                    "A player requests an email verification code.")),

    REGISTRATION_OPEN("registration-open", "Registrations are now open!", EmailCategory.REGISTRATION,
            new Trigger("Sports -> Admin", true,
                    "Sent automatically to all participants when status changes to Registration Open.")),

    TOURNAMENT_START("tournament-start", "Welcome to the tournament! 🚀", EmailCategory.TOURNAMENT,
            new Trigger(null, false,
                    "Defined for a future opening-ceremony flow."));

    private final String templateName;
    private final String defaultSubject;
    private final EmailCategory category;
    private final Trigger trigger;

    EmailTemplate(String templateName, String defaultSubject, EmailCategory category, Trigger trigger) {
        this.templateName = templateName;
        this.defaultSubject = defaultSubject;
        this.category = category;
        this.trigger = trigger;
    }

    public String templateName() {
        return "email/" + templateName;
    }

    public String defaultSubject() {
        return defaultSubject;
    }

    public EmailCategory category() {
        return category;
    }

    public Trigger trigger() {
        return trigger;
    }

    public enum EmailCategory {
        REGISTRATION, TOURNAMENT, MATCH, PRIZE, ANNOUNCEMENT, AUTH
    }

    public record Trigger(String menuPath, boolean wired, String description) {}
}
