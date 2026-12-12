package com.example.codingpet.domain;

import java.time.Instant;
import java.util.Objects;

public record FeedRecord(
        String actor,
        FeedItem item,
        Instant fedAt,
        long issueNumber
) {
    public FeedRecord {
        if (actor == null || actor.isBlank()) {
            throw new IllegalArgumentException("actor must not be blank");
        }
        item = Objects.requireNonNull(item, "item must not be null");
        fedAt = Objects.requireNonNull(fedAt, "fedAt must not be null");
    }
}
