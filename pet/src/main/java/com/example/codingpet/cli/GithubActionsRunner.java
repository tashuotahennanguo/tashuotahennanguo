package com.example.codingpet.cli;

import com.example.codingpet.config.PetProperties;
import com.example.codingpet.domain.CommitEvent;
import com.example.codingpet.domain.FeedItem;
import com.example.codingpet.domain.PetState;
import com.example.codingpet.domain.SvgTheme;
import com.example.codingpet.service.GithubEventFetcher;
import com.example.codingpet.service.PetEngineService;
import com.example.codingpet.service.ReadmeFeedBoardUpdater;
import com.example.codingpet.service.SvgRendererService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Profile("cli")
@Component
public class GithubActionsRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(GithubActionsRunner.class);
    private static final String DARK_SVG_SUFFIX = "-dark.svg";
    private static final String LIGHT_SVG_SUFFIX = "-light.svg";

    private final PetProperties petProperties;
    private final GithubEventFetcher githubEventFetcher;
    private final PetEngineService petEngineService;
    private final SvgRendererService svgRendererService;
    private final ReadmeFeedBoardUpdater readmeFeedBoardUpdater;

    GithubActionsRunner(
            PetProperties petProperties,
            GithubEventFetcher githubEventFetcher,
            PetEngineService petEngineService,
            SvgRendererService svgRendererService
    ) {
        this(petProperties, githubEventFetcher, petEngineService, svgRendererService, new ReadmeFeedBoardUpdater());
    }

    @Autowired
    public GithubActionsRunner(
            PetProperties petProperties,
            GithubEventFetcher githubEventFetcher,
            PetEngineService petEngineService,
            SvgRendererService svgRendererService,
            ReadmeFeedBoardUpdater readmeFeedBoardUpdater
    ) {
        this.petProperties = Objects.requireNonNull(petProperties, "petProperties must not be null");
        this.githubEventFetcher = Objects.requireNonNull(githubEventFetcher, "githubEventFetcher must not be null");
        this.petEngineService = Objects.requireNonNull(petEngineService, "petEngineService must not be null");
        this.svgRendererService = Objects.requireNonNull(svgRendererService, "svgRendererService must not be null");
        this.readmeFeedBoardUpdater = Objects.requireNonNull(readmeFeedBoardUpdater, "readmeFeedBoardUpdater must not be null");
    }

    @Override
    public void run(String... args) {
        String username = petProperties.getUsername();
        PetState state;
        int syncedCommits = 0;

        PetProperties.FeedProperties feed = petProperties.getFeed();
        if (feed != null && feed.isActive()) {
            FeedItem item = FeedItem.fromRaw(feed.getItem());
            state = petEngineService.processFeed(username, feed.getActor(), item, feed.getIssueNumber());
            log.info("Processed visitor feed interaction: actor={}, item={}, issue={}",
                    feed.getActor(), item, feed.getIssueNumber());
        } else {
            state = petEngineService.getPetState(username);
            Set<String> knownShas = Set.copyOf(state.getRecentCommitShas());
            try {
                List<CommitEvent> events = githubEventFetcher.fetchRecentCommits(username, knownShas);
                for (CommitEvent event : events) {
                    state = petEngineService.processCommit(username, event);
                }
                syncedCommits = events.size();
            } catch (RuntimeException ex) {
                log.warn("GitHub events fetch failed for user {}, continuing with local state settlement: {}",
                        username, ex.getMessage());
            }
        }

        Path darkSvgPath = Path.of(petProperties.getSvgOutputPath());
        String darkSvg = svgRendererService.render(state);
        writeFileAtomically(darkSvgPath, darkSvg);

        Path lightSvgPath = resolveLightSvgPath(darkSvgPath);
        if (lightSvgPath != null) {
            String lightSvg = svgRendererService.render(state, SvgTheme.LIGHT);
            writeFileAtomically(lightSvgPath, lightSvg);
        }

        if (StringUtils.hasText(petProperties.getReadmePath())) {
            readmeFeedBoardUpdater.updateFeedBoard(Path.of(petProperties.getReadmePath().trim()), state);
        }

        log.info("Coding Pet CLI completed: user={}, syncedCommits={}, level={}, hunger={}, health={}, status={}, darkSvg={}, lightSvg={}",
                state.getUsername(),
                syncedCommits,
                state.getLevel(),
                state.getHunger(),
                state.getHealth(),
                state.getStatus(),
                darkSvgPath.toAbsolutePath(),
                lightSvgPath != null ? lightSvgPath.toAbsolutePath() : "skipped");
    }

    private Path resolveLightSvgPath(Path darkSvgPath) {
        if (StringUtils.hasText(petProperties.getLightSvgOutputPath())) {
            return Path.of(petProperties.getLightSvgOutputPath().trim());
        }
        String fileName = darkSvgPath.getFileName() != null ? darkSvgPath.getFileName().toString() : "";
        if (fileName.endsWith(DARK_SVG_SUFFIX)) {
            String lightFileName = fileName.substring(0, fileName.length() - DARK_SVG_SUFFIX.length()) + LIGHT_SVG_SUFFIX;
            return darkSvgPath.getParent() != null
                    ? darkSvgPath.getParent().resolve(lightFileName)
                    : Path.of(lightFileName);
        }
        return null;
    }

    private void writeFileAtomically(Path targetPath, String content) {
        Path parent = targetPath.getParent();
        Path tempFile = null;
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path targetDir = parent != null ? parent : Path.of(".");
            tempFile = Files.createTempFile(targetDir, targetPath.getFileName().toString() + ".", ".tmp");
            Files.writeString(tempFile, content, StandardCharsets.UTF_8);
            try {
                Files.move(tempFile, targetPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException cleanupEx) {
                    ex.addSuppressed(cleanupEx);
                }
            }
            throw new IllegalStateException("Failed to write pet SVG to " + targetPath, ex);
        }
    }
}
