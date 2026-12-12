package com.example.codingpet.cli;

import com.example.codingpet.config.PetProperties;
import com.example.codingpet.domain.CommitEvent;
import com.example.codingpet.domain.FeedItem;
import com.example.codingpet.domain.FeedRecord;
import com.example.codingpet.domain.PetState;
import com.example.codingpet.domain.SvgTheme;
import com.example.codingpet.service.GithubEventFetcher;
import com.example.codingpet.service.PetEngineService;
import com.example.codingpet.service.ReadmeFeedBoardUpdater;
import com.example.codingpet.service.SvgRendererService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GithubActionsRunnerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-13T09:00:00Z");

    @TempDir
    Path tempDir;

    @Mock
    private GithubEventFetcher githubEventFetcher;

    @Mock
    private PetEngineService petEngineService;

    @Mock
    private SvgRendererService svgRendererService;

    @Test
    @DisplayName("CLI 模式拉取提交 -> 结算状态 -> 原子导出 pet.svg")
    void run_whenEventsFetched_processesCommitsAndWritesSvgFile() throws Exception {
        Path svgPath = tempDir.resolve("output/pet.svg");
        PetProperties properties = createProperties(svgPath);
        GithubActionsRunner runner = new GithubActionsRunner(
                properties, githubEventFetcher, petEngineService, svgRendererService
        );

        PetState initialState = PetState.createDefault("octocat", "Java酱", FIXED_NOW);
        initialState.setRecentCommitShas(List.of("sha-old"));
        CommitEvent fetched = new CommitEvent("sha-new", FIXED_NOW, 30, 5, List.of("AppTest.java"), false);
        PetState updatedState = PetState.createDefault("octocat", "Java酱", FIXED_NOW);
        updatedState.setExp(20);

        when(petEngineService.getPetState("octocat")).thenReturn(initialState);
        when(githubEventFetcher.fetchRecentCommits("octocat", Set.of("sha-old"))).thenReturn(List.of(fetched));
        when(petEngineService.processCommit("octocat", fetched)).thenReturn(updatedState);
        when(svgRendererService.render(updatedState)).thenReturn("<svg width=\"420\" height=\"160\">updated</svg>");

        runner.run();

        verify(petEngineService).processCommit("octocat", fetched);
        assertThat(Files.exists(svgPath)).isTrue();
        assertThat(Files.readString(svgPath, StandardCharsets.UTF_8))
                .isEqualTo("<svg width=\"420\" height=\"160\">updated</svg>");
    }

    @Test
    @DisplayName("GitHub API 拉取异常时降级兜底，仍完成本地结算并导出 pet.svg")
    void run_whenGithubFetchFails_stillExportsSvgFromSettledState() throws Exception {
        Path svgPath = tempDir.resolve("pet.svg");
        PetProperties properties = createProperties(svgPath);
        GithubActionsRunner runner = new GithubActionsRunner(
                properties, githubEventFetcher, petEngineService, svgRendererService
        );

        PetState settledState = PetState.createDefault("octocat", "Java酱", FIXED_NOW);
        when(petEngineService.getPetState("octocat")).thenReturn(settledState);
        when(githubEventFetcher.fetchRecentCommits(eq("octocat"), any()))
                .thenThrow(new IllegalStateException("GitHub API rate limit exceeded"));
        when(svgRendererService.render(settledState)).thenReturn("<svg>fallback</svg>");

        runner.run();

        verify(petEngineService, never()).processCommit(any(), any());
        assertThat(Files.readString(svgPath, StandardCharsets.UTF_8)).isEqualTo("<svg>fallback</svg>");
    }

    @Test
    @DisplayName("访客投喂模式自动结算、输出深浅双主题 SVG 并刷新 README 投喂榜")
    void run_whenFeedModeActive_processesFeedOutputsDualThemeSvgsAndUpdatesReadme() throws Exception {
        Path darkSvgPath = tempDir.resolve("assets/pet-dark.svg");
        Path lightSvgPath = tempDir.resolve("assets/pet-light.svg");
        Path readmePath = tempDir.resolve("README.md");
        Files.writeString(readmePath, "# Hi\n<!-- FEEDERS:START -->\nold\n<!-- FEEDERS:END -->\n", StandardCharsets.UTF_8);

        PetProperties properties = createProperties(darkSvgPath);
        properties.setReadmePath(readmePath.toString());
        properties.getFeed().setActor("alice");
        properties.getFeed().setItem("coffee");
        properties.getFeed().setIssueNumber(7L);

        GithubActionsRunner runner = new GithubActionsRunner(
                properties, githubEventFetcher, petEngineService, svgRendererService, new ReadmeFeedBoardUpdater()
        );

        PetState fedState = PetState.createDefault("octocat", "Java酱", FIXED_NOW);
        fedState.setRecentFeeders(List.of(new FeedRecord("alice", FeedItem.COFFEE, FIXED_NOW, 7L)));

        when(petEngineService.processFeed("octocat", "alice", FeedItem.COFFEE, 7L)).thenReturn(fedState);
        when(svgRendererService.render(fedState)).thenReturn("<svg>dark</svg>");
        when(svgRendererService.render(fedState, SvgTheme.LIGHT)).thenReturn("<svg>light</svg>");

        runner.run();

        verify(githubEventFetcher, never()).fetchRecentCommits(any(), any());
        verify(petEngineService).processFeed("octocat", "alice", FeedItem.COFFEE, 7L);
        assertThat(Files.readString(darkSvgPath, StandardCharsets.UTF_8)).isEqualTo("<svg>dark</svg>");
        assertThat(Files.readString(lightSvgPath, StandardCharsets.UTF_8)).isEqualTo("<svg>light</svg>");
        assertThat(Files.readString(readmePath, StandardCharsets.UTF_8))
                .contains("@alice")
                .contains("☕咖啡");
    }

    private PetProperties createProperties(Path svgPath) {
        PetProperties properties = new PetProperties();
        properties.setUsername("octocat");
        properties.setSvgOutputPath(svgPath.toString());
        return properties;
    }
}
