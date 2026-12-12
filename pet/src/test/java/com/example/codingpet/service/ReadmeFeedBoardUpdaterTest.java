package com.example.codingpet.service;

import com.example.codingpet.domain.FeedItem;
import com.example.codingpet.domain.FeedRecord;
import com.example.codingpet.domain.PetState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReadmeFeedBoardUpdaterTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-13T09:00:00Z");

    @TempDir
    Path tempDir;

    private final ReadmeFeedBoardUpdater updater = new ReadmeFeedBoardUpdater();

    @Test
    @DisplayName("存在锚点时仅替换最新投喂榜区块并最多保留前 5 位访客")
    void updateFeedBoard_replacesMarkerSectionAndLimitsToTop5() throws Exception {
        Path readme = tempDir.resolve("README.md");
        Files.writeString(readme, "header\n<!-- FEEDERS:START -->\nplaceholder\n<!-- FEEDERS:END -->\nfooter\n", StandardCharsets.UTF_8);

        PetState state = PetState.createDefault("octocat", "Java酱", FIXED_NOW);
        state.setRecentFeeders(List.of(
                new FeedRecord("u1", FeedItem.SNACK, FIXED_NOW, 1L),
                new FeedRecord("u2", FeedItem.COFFEE, FIXED_NOW, 2L),
                new FeedRecord("u3", FeedItem.SNACK, FIXED_NOW, 3L),
                new FeedRecord("u4", FeedItem.COFFEE, FIXED_NOW, 4L),
                new FeedRecord("u5", FeedItem.SNACK, FIXED_NOW, 5L),
                new FeedRecord("u6", FeedItem.COFFEE, FIXED_NOW, 6L)
        ));

        boolean changed = updater.updateFeedBoard(readme, state);

        assertThat(changed).isTrue();
        String updated = Files.readString(readme, StandardCharsets.UTF_8);
        assertThat(updated).startsWith("header\n<!-- FEEDERS:START -->\n");
        assertThat(updated).endsWith("<!-- FEEDERS:END -->\nfooter\n");
        assertThat(updated).contains("@u1", "@u5").doesNotContain("@u6");
    }

    @Test
    @DisplayName("缺少锚点或文件不存在时安全返回 false 且不修改文件")
    void updateFeedBoard_whenMarkersMissing_skipsSafely() throws Exception {
        Path readme = tempDir.resolve("NO_MARKERS.md");
        Files.writeString(readme, "# Plain README\n", StandardCharsets.UTF_8);

        PetState state = PetState.createDefault("octocat", "Java酱", FIXED_NOW);

        assertThat(updater.updateFeedBoard(readme, state)).isFalse();
        assertThat(updater.updateFeedBoard(tempDir.resolve("missing.md"), state)).isFalse();
        assertThat(Files.readString(readme, StandardCharsets.UTF_8)).isEqualTo("# Plain README\n");
    }
}
