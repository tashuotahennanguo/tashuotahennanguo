package com.example.codingpet.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record CommitEvent(
        String commitSha,
        Instant timestamp,
        int addedLines,
        int deletedLines,
        List<String> changedFiles,
        boolean ciFailed
) {
    public CommitEvent {
        if (addedLines < 0 || deletedLines < 0) {
            throw new IllegalArgumentException("addedLines and deletedLines must be non-negative");
        }
        changedFiles = changedFiles == null
                ? List.of()
                : changedFiles.stream().filter(Objects::nonNull).toList();
    }
}
