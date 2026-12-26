package com.arengineering.migrationcompanion.watch;

import java.time.Instant;

/**
 * One entry in the side-panel feed: what the companion saw and what it advises.
 *
 * <p>{@code mood} drives the avatar in the panel (watching, thinking, happy,
 * doubting, alert, paused) so the companion visibly reacts to real activity.
 * {@code searchQuery} is non-null only when the companion admitted uncertainty
 * and suggested checking online; the panel then offers a "Check online"
 * button. It never claims to have searched by itself.
 */
public record CompanionEvent(String type, String message, Instant at, String mood, String searchQuery) {

    public static CompanionEvent of(String type, String message) {
        return new CompanionEvent(type, message, Instant.now(), moodForType(type), null);
    }

    public static CompanionEvent of(String type, String message, String mood, String searchQuery) {
        return new CompanionEvent(type, message, Instant.now(),
                mood == null || mood.isBlank() ? moodForType(type) : mood, searchQuery);
    }

    static String moodForType(String type) {
        return switch (type == null ? "" : type) {
            case "fixed", "validation" -> "happy";
            case "new-finding", "warning" -> "alert";
            case "screen-advice", "advice" -> "watching";
            default -> "watching";
        };
    }
}
