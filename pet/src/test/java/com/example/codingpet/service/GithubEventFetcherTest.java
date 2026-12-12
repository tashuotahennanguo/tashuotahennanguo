package com.example.codingpet.service;

import com.example.codingpet.config.PetProperties;
import com.example.codingpet.domain.CommitEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GithubEventFetcherTest {

    private MockRestServiceServer mockServer;
    private GithubEventFetcher fetcher;

    @BeforeEach
    void setUp() {
        PetProperties properties = new PetProperties();
        properties.setUsername("octocat");
        properties.setGithubApiBaseUrl("https://api.github.test");
        properties.setGithubToken("ghp_test_token");

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getGithubApiBaseUrl())
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getGithubToken());
        mockServer = MockRestServiceServer.bindTo(builder).build();
        fetcher = new GithubEventFetcher(builder.build(), properties);
    }

    @Test
    @DisplayName("解析 PushEvent、跳过非 Push 事件与已处理 SHA，并补全详情按时间升序返回")
    void fetchRecentCommits_whenMixedEvents_filtersEnrichesAndSortsChronologically() {
        String eventsJson = """
                [
                  {
                    "type": "WatchEvent",
                    "created_at": "2026-12-13T10:00:00Z",
                    "repo": {"name": "octocat/other"}
                  },
                  {
                    "type": "PushEvent",
                    "created_at": "2026-12-13T09:00:00Z",
                    "repo": {"name": "octocat/coding-pet"},
                    "payload": {
                      "commits": [
                        {"sha": "sha-known"},
                        {"sha": "sha-newer"}
                      ]
                    }
                  },
                  {
                    "type": "PushEvent",
                    "created_at": "2026-12-13T07:00:00Z",
                    "repo": {"name": "octocat/coding-pet"},
                    "payload": {
                      "head": "sha-older"
                    }
                  }
                ]
                """;

        String newerDetailJson = """
                {
                  "sha": "sha-newer",
                  "commit": {
                    "committer": {"date": "2026-12-13T08:55:00Z"}
                  },
                  "stats": {"additions": 42, "deletions": 8},
                  "files": [
                    {"filename": "src/main/java/App.java"},
                    {"filename": "src/test/java/AppTest.java"}
                  ]
                }
                """;

        String olderDetailJson = """
                {
                  "sha": "sha-older",
                  "commit": {
                    "author": {"date": "2026-12-13T06:50:00Z"}
                  },
                  "stats": {"additions": 10, "deletions": 2},
                  "files": [
                    {"filename": "README.md"}
                  ]
                }
                """;

        mockServer.expect(requestTo("https://api.github.test/users/octocat/events?per_page=30"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer ghp_test_token"))
                .andRespond(withSuccess(eventsJson, MediaType.APPLICATION_JSON));

        mockServer.expect(requestTo("https://api.github.test/repos/octocat/coding-pet/commits/sha-newer"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(newerDetailJson, MediaType.APPLICATION_JSON));

        mockServer.expect(requestTo("https://api.github.test/repos/octocat/coding-pet/commits/sha-older"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(olderDetailJson, MediaType.APPLICATION_JSON));

        List<CommitEvent> events = fetcher.fetchRecentCommits("octocat", Set.of("sha-known"));

        mockServer.verify();
        assertThat(events).hasSize(2);

        CommitEvent first = events.get(0);
        assertThat(first.commitSha()).isEqualTo("sha-older");
        assertThat(first.timestamp()).isEqualTo(Instant.parse("2026-12-13T06:50:00Z"));
        assertThat(first.addedLines()).isEqualTo(10);
        assertThat(first.deletedLines()).isEqualTo(2);
        assertThat(first.changedFiles()).containsExactly("README.md");

        CommitEvent second = events.get(1);
        assertThat(second.commitSha()).isEqualTo("sha-newer");
        assertThat(second.timestamp()).isEqualTo(Instant.parse("2026-12-13T08:55:00Z"));
        assertThat(second.addedLines()).isEqualTo(42);
        assertThat(second.deletedLines()).isEqualTo(8);
        assertThat(second.changedFiles()).containsExactly("src/main/java/App.java", "src/test/java/AppTest.java");
    }

    @Test
    @DisplayName("单条 Commit 详情接口失败时降级返回 PushEvent 基础元数据而不中断同步")
    void fetchRecentCommits_whenCommitDetailFails_degradesGracefully() {
        String eventsJson = """
                [
                  {
                    "type": "PushEvent",
                    "created_at": "2026-12-13T08:00:00Z",
                    "repo": {"name": "octocat/private-repo"},
                    "payload": {
                      "commits": [{"sha": "sha-fallback"}]
                    }
                  }
                ]
                """;

        mockServer.expect(requestTo("https://api.github.test/users/octocat/events?per_page=30"))
                .andRespond(withSuccess(eventsJson, MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo("https://api.github.test/repos/octocat/private-repo/commits/sha-fallback"))
                .andRespond(withServerError());

        List<CommitEvent> events = fetcher.fetchRecentCommits("octocat", Set.of());

        mockServer.verify();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).commitSha()).isEqualTo("sha-fallback");
        assertThat(events.get(0).timestamp()).isEqualTo(Instant.parse("2026-12-13T08:00:00Z"));
        assertThat(events.get(0).addedLines()).isZero();
        assertThat(events.get(0).changedFiles()).isEmpty();
    }

    @Test
    @DisplayName("顶层 Events 接口失败时抛出带根因的 IllegalStateException")
    void fetchRecentCommits_whenEventsEndpointFails_throwsIllegalStateException() {
        mockServer.expect(requestTo("https://api.github.test/users/octocat/events?per_page=30"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> fetcher.fetchRecentCommits("octocat", Set.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Failed to fetch GitHub events");
        mockServer.verify();
    }

    @Test
    @DisplayName("用户名与默认配置均为空白时抛出 IllegalArgumentException 且不发请求")
    void fetchRecentCommits_whenUsernameBlank_throwsIllegalArgumentException() {
        PetProperties blankProps = new PetProperties();
        blankProps.setUsername("  ");
        GithubEventFetcher blankFetcher = new GithubEventFetcher(RestClient.builder().build(), blankProps);

        assertThatThrownBy(() -> blankFetcher.fetchRecentCommits("  ", Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("username");
    }
}
