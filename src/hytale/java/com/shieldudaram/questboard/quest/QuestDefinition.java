package com.shieldudaram.questboard.quest;

public record QuestDefinition(String id, String title, String summary, String statusTag) {

    public QuestDefinition {
        id = sanitize(id, "unknown");
        title = sanitize(title, "Untitled Quest");
        summary = sanitize(summary, "No summary available.");
        statusTag = sanitize(statusTag, "Unknown");
    }

    private static String sanitize(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }
}
