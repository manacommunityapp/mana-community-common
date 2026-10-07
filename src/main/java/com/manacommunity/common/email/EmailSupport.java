package com.manacommunity.common.email;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/**
 * Shared building blocks for email notifications: common template variables and formatting helpers.
 */
@Component
@RequiredArgsConstructor
public class EmailSupport {

    public static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy");
    public static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("hh:mm a");

    private final EmailProperties props;

    public EmailProperties props() {
        return props;
    }

    /** Variables every template needs (appName, baseUrl, recipientName, year). */
    public Map<String, Object> baseVars(String recipientName) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("appName", props.getFromName());
        vars.put("baseUrl", props.getBaseUrl());
        vars.put("recipientName", isBlank(recipientName) ? "there" : recipientName);
        vars.put("year", LocalDate.now().getYear());
        return vars;
    }

    public String formatDate(LocalDate d) {
        return d == null ? "TBA" : d.format(DATE_FMT);
    }

    public String formatTime(LocalDateTime dt) {
        return dt == null ? "TBA" : dt.format(TIME_FMT);
    }

    public String formatDateTime(LocalDateTime dt) {
        return dt == null ? "" : dt.format(DATE_FMT) + " " + dt.format(TIME_FMT);
    }

    public String prettify(String enumName) {
        if (isBlank(enumName)) return "";
        String[] parts = enumName.toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
        }
        return sb.toString().trim();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
