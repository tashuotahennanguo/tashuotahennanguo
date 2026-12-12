package com.example.codingpet.domain;

import java.util.Locale;

public enum FeedItem {

    SNACK("零食", "🍖"),
    COFFEE("咖啡", "☕");

    private final String displayName;
    private final String emoji;

    FeedItem(String displayName, String emoji) {
        this.displayName = displayName;
        this.emoji = emoji;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getEmoji() {
        return emoji;
    }

    public static FeedItem fromRaw(String raw) {
        if (raw == null || raw.isBlank()) {
            return SNACK;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (normalized.contains("coffee") || normalized.contains("cafe") || normalized.contains("咖啡")) {
            return COFFEE;
        }
        return SNACK;
    }
}
