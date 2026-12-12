package com.example.codingpet.service;

import com.example.codingpet.config.PetProperties;
import com.example.codingpet.domain.CommitEvent;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class GithubEventFetcher {

    private static final Logger log = LoggerFactory.getLogger(GithubEventFetcher.class);

    static final int EVENTS_PER_PAGE = 30;
    static final int MAX_COMMITS_PER_FETCH = 20;
    private static final int CONNECT_TIMEOUT_MS = (int) Duration.ofSeconds(5).toMillis();
    private static final int READ_TIMEOUT_MS = (int) Duration.ofSeconds(10).toMillis();
    private static final String GITHUB_ACCEPT = "application/vnd.github+json";
    private static final String GITHUB_API_VERSION = "2022-11-28";

    private final RestClient restClient;
    private final PetProperties petProperties;

    @Autowired
    public GithubEventFetcher(RestClient.Builder restClientBuilder, PetProperties petProperties) {
        this(buildDefaultRestClient(restClientBuilder, petProperties), petProperties);
    }

    GithubEventFetcher(RestClient restClient, PetProperties petProperties) {
        this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
        this.petProperties = Objects.requireNonNull(petProperties, "petProperties must not be null");
    }

    private static RestClient buildDefaultRestClient(RestClient.Builder builder, PetProperties properties) {
        Objects.requireNonNull(builder, "restClientBuilder must not be null");
        Objects.requireNonNull(properties, "petProperties must not be null");

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT_MS);
        requestFactory.setReadTimeout(READ_TIMEOUT_MS);

        String baseUrl = StringUtils.hasText(properties.getGithubApiBaseUrl())
                ? properties.getGithubApiBaseUrl().trim()
                : "https://api.github.com";

        RestClient.Builder configured = builder
                .requestFactory(requestFactory)
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, GITHUB_ACCEPT)
                .defaultHeader("X-GitHub-Api-Version", GITHUB_API_VERSION)
                .defaultHeader(HttpHeaders.USER_AGENT, "coding-pet-app");

        if (StringUtils.hasText(properties.getGithubToken())) {
            configured.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getGithubToken().trim());
        }
        return configured.build();
    }

    public List<CommitEvent> fetchRecentCommits(String username) {
        return fetchRecentCommits(username, Set.of());
    }

    /**
     * 拉取用户最近的 GitHub PushEvent，并按提交时间升序返回未处理过的 CommitEvent。
     * 单个 Commit 详情接口失败时降级保留基础提交信息，避免阻断整批同步。
     */
    public List<CommitEvent> fetchRecentCommits(String username, Set<String> knownShas) {
        String targetUser = StringUtils.hasText(username) ? username.trim() : petProperties.getUsername();
        if (!StringUtils.hasText(targetUser)) {
            throw new IllegalArgumentException("GitHub username must not be blank");
        }
        Set<String> processed = knownShas != null ? knownShas : Set.of();

        JsonNode eventsNode;
        try {
            eventsNode = restClient.get()
                    .uri("/users/{username}/events?per_page={perPage}", targetUser, EVENTS_PER_PAGE)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException ex) {
            throw new IllegalStateException("Failed to fetch GitHub events for user " + targetUser, ex);
        }

        if (eventsNode == null || !eventsNode.isArray()) {
            return List.of();
        }

        Map<String, CommitCandidate> candidates = extractPushCandidates(eventsNode, processed);
        if (candidates.isEmpty()) {
            return List.of();
        }

        List<CommitEvent> result = new ArrayList<>(candidates.size());
        for (CommitCandidate candidate : candidates.values()) {
            result.add(enrichCommitDetail(candidate));
        }
        result.sort(Comparator.comparing(CommitEvent::timestamp));
        return result;
    }

    private Map<String, CommitCandidate> extractPushCandidates(JsonNode eventsNode, Set<String> knownShas) {
        Map<String, CommitCandidate> candidates = new LinkedHashMap<>();
        for (JsonNode event : eventsNode) {
            if (!"PushEvent".equals(event.path("type").asText())) {
                continue;
            }
            String repoFullName = event.path("repo").path("name").asText("");
            Instant eventTime = parseInstantOrNow(event.path("created_at").asText(""));
            JsonNode payload = event.path("payload");
            JsonNode commits = payload.path("commits");

            if (commits.isArray() && !commits.isEmpty()) {
                for (JsonNode commitNode : commits) {
                    String sha = commitNode.path("sha").asText("").trim();
                    addCandidateIfEligible(candidates, knownShas, sha, repoFullName, eventTime);
                    if (candidates.size() >= MAX_COMMITS_PER_FETCH) {
                        return candidates;
                    }
                }
            } else {
                String headSha = payload.path("head").asText("").trim();
                addCandidateIfEligible(candidates, knownShas, headSha, repoFullName, eventTime);
                if (candidates.size() >= MAX_COMMITS_PER_FETCH) {
                    return candidates;
                }
            }
        }
        return candidates;
    }

    private void addCandidateIfEligible(
            Map<String, CommitCandidate> candidates,
            Set<String> knownShas,
            String sha,
            String repoFullName,
            Instant eventTime
    ) {
        if (!StringUtils.hasText(sha) || knownShas.contains(sha) || candidates.containsKey(sha)) {
            return;
        }
        candidates.put(sha, new CommitCandidate(sha, repoFullName, eventTime));
    }

    private CommitEvent enrichCommitDetail(CommitCandidate candidate) {
        String[] repoParts = splitRepoName(candidate.repoFullName());
        if (repoParts == null) {
            return new CommitEvent(candidate.sha(), candidate.eventTime(), 0, 0, List.of(), false);
        }

        try {
            JsonNode detail = restClient.get()
                    .uri("/repos/{owner}/{repo}/commits/{sha}", repoParts[0], repoParts[1], candidate.sha())
                    .retrieve()
                    .body(JsonNode.class);

            if (detail == null) {
                return new CommitEvent(candidate.sha(), candidate.eventTime(), 0, 0, List.of(), false);
            }

            int additions = Math.max(0, detail.path("stats").path("additions").asInt(0));
            int deletions = Math.max(0, detail.path("stats").path("deletions").asInt(0));

            List<String> changedFiles = new ArrayList<>();
            JsonNode filesNode = detail.path("files");
            if (filesNode.isArray()) {
                for (JsonNode fileNode : filesNode) {
                    String filename = fileNode.path("filename").asText("").trim();
                    if (StringUtils.hasText(filename)) {
                        changedFiles.add(filename);
                    }
                }
            }

            Instant commitTime = resolveCommitTimestamp(detail, candidate.eventTime());
            return new CommitEvent(candidate.sha(), commitTime, additions, deletions, changedFiles, false);
        } catch (RestClientException ex) {
            log.warn("Failed to fetch commit detail for {}@{}, degrading to basic PushEvent metadata: {}",
                    candidate.repoFullName(), candidate.sha(), ex.getMessage());
            return new CommitEvent(candidate.sha(), candidate.eventTime(), 0, 0, List.of(), false);
        }
    }

    private static Instant resolveCommitTimestamp(JsonNode detail, Instant fallback) {
        String committerDate = detail.path("commit").path("committer").path("date").asText("");
        if (StringUtils.hasText(committerDate)) {
            try {
                return Instant.parse(committerDate.trim());
            } catch (DateTimeParseException ignored) {
                // fallback to author date or PushEvent created_at
            }
        }
        String authorDate = detail.path("commit").path("author").path("date").asText("");
        if (StringUtils.hasText(authorDate)) {
            try {
                return Instant.parse(authorDate.trim());
            } catch (DateTimeParseException ignored) {
                // fallback to PushEvent created_at
            }
        }
        return fallback;
    }

    private static Instant parseInstantOrNow(String raw) {
        if (StringUtils.hasText(raw)) {
            try {
                return Instant.parse(raw.trim());
            } catch (DateTimeParseException ignored) {
                // fallback to current UTC instant
            }
        }
        return Instant.now();
    }

    private static String[] splitRepoName(String repoFullName) {
        if (!StringUtils.hasText(repoFullName)) {
            return null;
        }
        String[] parts = repoFullName.trim().split("/", 2);
        if (parts.length != 2 || !StringUtils.hasText(parts[0]) || !StringUtils.hasText(parts[1])) {
            return null;
        }
        return parts;
    }

    private record CommitCandidate(String sha, String repoFullName, Instant eventTime) {
    }
}
