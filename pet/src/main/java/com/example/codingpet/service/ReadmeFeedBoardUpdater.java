package com.example.codingpet.service;

import com.example.codingpet.domain.FeedRecord;
import com.example.codingpet.domain.PetState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class ReadmeFeedBoardUpdater {

    private static final Logger log = LoggerFactory.getLogger(ReadmeFeedBoardUpdater.class);

    static final String START_MARKER = "<!-- FEEDERS:START -->";
    static final String END_MARKER = "<!-- FEEDERS:END -->";
    private static final int DISPLAY_LIMIT = 5;

    /**
     * 更新 README 中位于 FEEDERS 锚点之间的“最新投喂榜”区块。
     * 文件不存在或缺少锚点时安全跳过，不阻断主流程。
     *
     * @return 文件内容是否发生了变更
     */
    public boolean updateFeedBoard(Path readmePath, PetState state) {
        Objects.requireNonNull(state, "state must not be null");
        if (readmePath == null || !Files.exists(readmePath)) {
            return false;
        }
        try {
            String original = Files.readString(readmePath, StandardCharsets.UTF_8);
            int startIdx = original.indexOf(START_MARKER);
            int endIdx = original.indexOf(END_MARKER);
            if (startIdx < 0 || endIdx < 0 || endIdx <= startIdx) {
                log.debug("Skip feed board update: markers not found in {}", readmePath);
                return false;
            }

            String lineSeparator = original.contains("\r\n") ? "\r\n" : "\n";
            String renderedBoard = renderFeedBoardHtml(state.getRecentFeeders());
            String replacement = START_MARKER + lineSeparator + renderedBoard + lineSeparator + END_MARKER;
            String updated = original.substring(0, startIdx)
                    + replacement
                    + original.substring(endIdx + END_MARKER.length());

            if (updated.equals(original)) {
                return false;
            }
            writeAtomically(readmePath, updated);
            return true;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to update feed board in " + readmePath, ex);
        }
    }

    static String renderFeedBoardHtml(List<FeedRecord> recentFeeders) {
        if (recentFeeders == null || recentFeeders.isEmpty()) {
            return "<sub>🏆 <b>最新投喂榜</b>：虚位以待，点击上方按钮成为第一位投喂官吧 ✨</sub>";
        }
        String entries = recentFeeders.stream()
                .limit(DISPLAY_LIMIT)
                .map(record -> "<a href=\"https://github.com/" + record.actor() + "\">@" + record.actor() + "</a> ("
                        + record.item().getEmoji() + record.item().getDisplayName() + ")")
                .collect(Collectors.joining(" · "));
        return "<sub>🏆 <b>最新投喂榜</b>：" + entries + "</sub>";
    }

    private void writeAtomically(Path targetPath, String content) throws IOException {
        Path parent = targetPath.getParent();
        Path targetDir = parent != null ? parent : Path.of(".");
        Path tempFile = Files.createTempFile(targetDir, targetPath.getFileName().toString() + ".", ".tmp");
        try {
            Files.writeString(tempFile, content, StandardCharsets.UTF_8);
            try {
                Files.move(tempFile, targetPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            Files.deleteIfExists(tempFile);
            throw ex;
        }
    }
}
