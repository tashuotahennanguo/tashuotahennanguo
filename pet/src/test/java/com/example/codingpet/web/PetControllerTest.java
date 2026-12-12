package com.example.codingpet.web;

import com.example.codingpet.domain.CommitEvent;
import com.example.codingpet.domain.PetState;
import com.example.codingpet.domain.PetStatus;
import com.example.codingpet.service.GithubEventFetcher;
import com.example.codingpet.service.PetEngineService;
import com.example.codingpet.service.SvgRendererService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PetController.class)
@ActiveProfiles("web")
class PetControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PetEngineService petEngineService;

    @MockBean
    private SvgRendererService svgRendererService;

    @MockBean
    private GithubEventFetcher githubEventFetcher;

    @Test
    @DisplayName("GET /api/v1/pet/{username}.svg 返回正确的 SVG Content-Type 与防缓存响应头")
    void getPetSvg_whenValidUsername_returnsSvgWithNoCacheHeaders() throws Exception {
        PetState state = PetState.createDefault("demo", "Java酱", Instant.parse("2026-12-13T00:00:00Z"));
        when(petEngineService.getPetState("demo")).thenReturn(state);
        when(svgRendererService.render(state)).thenReturn("<svg width=\"420\" height=\"160\">Java酱</svg>");

        mockMvc.perform(get("/api/v1/pet/demo.svg"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString("image/svg+xml")))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString("utf-8")))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-cache, no-store, must-revalidate, max-age=0"))
                .andExpect(content().string("<svg width=\"420\" height=\"160\">Java酱</svg>"));

        verify(petEngineService).getPetState("demo");
        verify(svgRendererService).render(state);
    }

    @Test
    @DisplayName("GET /api/v1/pet/{username}.svg 传入空白用户名返回 400 且不调用核心服务")
    void getPetSvg_whenBlankUsername_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/pet/   .svg"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("username")));

        verify(petEngineService, never()).getPetState(any());
        verify(svgRendererService, never()).render(any());
    }

    @Test
    @DisplayName("POST /api/v1/events/commit 接收 CommitEvent 并返回更新后的 PetState")
    void receiveCommitEvent_whenValidPayload_processesAndReturnsUpdatedState() throws Exception {
        PetState updated = PetState.createDefault("demo", "Java酱", Instant.parse("2026-12-13T00:00:00Z"));
        updated.setExp(20);
        updated.setHunger(95);
        updated.setStatus(PetStatus.HAPPY);
        updated.setLastBubbleText("写了单测，安全感满满！");

        when(petEngineService.processCommit(isNull(), any(CommitEvent.class))).thenReturn(updated);

        String payload = """
                {
                  "commitSha": "abc1234",
                  "timestamp": "2026-12-13T02:00:00Z",
                  "addedLines": 42,
                  "deletedLines": 8,
                  "changedFiles": ["src/test/java/DemoTest.java"],
                  "ciFailed": false
                }
                """;

        mockMvc.perform(post("/api/v1/events/commit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exp").value(20))
                .andExpect(jsonPath("$.hunger").value(95))
                .andExpect(jsonPath("$.status").value("HAPPY"))
                .andExpect(jsonPath("$.lastBubbleText").value("写了单测，安全感满满！"));

        verify(petEngineService).processCommit(
                isNull(),
                eq(new CommitEvent(
                        "abc1234",
                        Instant.parse("2026-12-13T02:00:00Z"),
                        42,
                        8,
                        List.of("src/test/java/DemoTest.java"),
                        false
                ))
        );
    }

    @Test
    @DisplayName("POST /api/v1/events/commit 传入非法参数返回 400 错误 JSON")
    void receiveCommitEvent_whenInvalidCommit_returnsBadRequest() throws Exception {
        when(petEngineService.processCommit(isNull(), any(CommitEvent.class)))
                .thenThrow(new IllegalArgumentException("commitSha must not be blank"));

        String blankShaPayload = """
                {
                  "commitSha": "  ",
                  "addedLines": 10,
                  "deletedLines": 0,
                  "changedFiles": ["App.java"],
                  "ciFailed": false
                }
                """;

        mockMvc.perform(post("/api/v1/events/commit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(blankShaPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("commitSha must not be blank"));

        String negativeLinesPayload = """
                {
                  "commitSha": "sha-neg",
                  "addedLines": -1,
                  "deletedLines": 0,
                  "changedFiles": ["App.java"],
                  "ciFailed": false
                }
                """;

        mockMvc.perform(post("/api/v1/events/commit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(negativeLinesPayload))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/v1/pet/sync 拉取 GitHub 提交并结算返回同步条数与最新状态")
    void syncFromGithub_whenCommitsFound_processesAndReturnsSummary() throws Exception {
        PetState current = PetState.createDefault("octocat", "Java酱", Instant.parse("2026-12-13T00:00:00Z"));
        current.setRecentCommitShas(List.of("sha-prev"));
        CommitEvent fetched = new CommitEvent("sha-gh-1", Instant.parse("2026-12-13T01:00:00Z"), 20, 5, List.of("App.java"), false);
        PetState updated = PetState.createDefault("octocat", "Java酱", Instant.parse("2026-12-13T01:00:00Z"));
        updated.setExp(20);

        when(petEngineService.getPetState("octocat")).thenReturn(current);
        when(githubEventFetcher.fetchRecentCommits("octocat", Set.of("sha-prev"))).thenReturn(List.of(fetched));
        when(petEngineService.processCommit("octocat", fetched)).thenReturn(updated);

        mockMvc.perform(post("/api/v1/pet/sync").param("username", "octocat"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.syncedCommits").value(1))
                .andExpect(jsonPath("$.state.exp").value(20));

        verify(petEngineService).processCommit("octocat", fetched);
    }

    @Test
    @DisplayName("POST /api/v1/pet/sync 上游 GitHub API 失败时返回 502 Bad Gateway")
    void syncFromGithub_whenUpstreamFails_returnsBadGateway() throws Exception {
        PetState current = PetState.createDefault("octocat", "Java酱", Instant.parse("2026-12-13T00:00:00Z"));
        when(petEngineService.getPetState(isNull())).thenReturn(current);
        when(githubEventFetcher.fetchRecentCommits("octocat", Set.of()))
                .thenThrow(new IllegalStateException("Failed to fetch GitHub events for user octocat"));

        mockMvc.perform(post("/api/v1/pet/sync"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").value(containsString("Failed to fetch GitHub events")));
    }
}
