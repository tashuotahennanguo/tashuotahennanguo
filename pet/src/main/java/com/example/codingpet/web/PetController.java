package com.example.codingpet.web;

import com.example.codingpet.domain.CommitEvent;
import com.example.codingpet.domain.PetState;
import com.example.codingpet.domain.SvgTheme;
import com.example.codingpet.service.GithubEventFetcher;
import com.example.codingpet.service.PetEngineService;
import com.example.codingpet.service.SvgRendererService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Profile("web")
@RestController
@RequestMapping("/api/v1")
public class PetController {

    private static final String SVG_CONTENT_TYPE = "image/svg+xml; charset=utf-8";
    private static final String NO_CACHE_HEADER = "no-cache, no-store, must-revalidate, max-age=0";

    private final PetEngineService petEngineService;
    private final SvgRendererService svgRendererService;
    private final GithubEventFetcher githubEventFetcher;

    public PetController(
            PetEngineService petEngineService,
            SvgRendererService svgRendererService,
            GithubEventFetcher githubEventFetcher
    ) {
        this.petEngineService = Objects.requireNonNull(petEngineService, "petEngineService must not be null");
        this.svgRendererService = Objects.requireNonNull(svgRendererService, "svgRendererService must not be null");
        this.githubEventFetcher = Objects.requireNonNull(githubEventFetcher, "githubEventFetcher must not be null");
    }

    @GetMapping(value = "/pet/{username}.svg", produces = SVG_CONTENT_TYPE)
    public ResponseEntity<String> getPetSvg(
            @PathVariable("username") String username,
            @RequestParam(value = "theme", required = false) String theme
    ) {
        if (!StringUtils.hasText(username)) {
            throw new IllegalArgumentException("username must not be blank");
        }
        PetState state = petEngineService.getPetState(username.trim());
        SvgTheme resolvedTheme = SvgTheme.fromRaw(theme);
        String svg = resolvedTheme == SvgTheme.LIGHT
                ? svgRendererService.render(state, SvgTheme.LIGHT)
                : svgRendererService.render(state);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, SVG_CONTENT_TYPE)
                .header(HttpHeaders.CACHE_CONTROL, NO_CACHE_HEADER)
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header(HttpHeaders.EXPIRES, "0")
                .body(svg);
    }

    @PostMapping(value = "/events/commit", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PetState> receiveCommitEvent(
            @RequestParam(value = "username", required = false) String username,
            @RequestBody CommitEvent event
    ) {
        PetState updated = petEngineService.processCommit(username, event);
        return ResponseEntity.ok(updated);
    }

    @PostMapping(value = "/pet/sync", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> syncFromGithub(
            @RequestParam(value = "username", required = false) String username
    ) {
        PetState current = petEngineService.getPetState(username);
        String targetUsername = current.getUsername();
        Set<String> knownShas = Set.copyOf(current.getRecentCommitShas());

        List<CommitEvent> fetchedEvents = githubEventFetcher.fetchRecentCommits(targetUsername, knownShas);
        PetState latest = current;
        for (CommitEvent event : fetchedEvents) {
            latest = petEngineService.processCommit(targetUsername, event);
        }

        return ResponseEntity.ok(Map.of(
                "syncedCommits", fetchedEvents.size(),
                "state", latest
        ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", ex.getMessage() != null ? ex.getMessage() : "Invalid request"));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleUpstreamError(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(Map.of("error", ex.getMessage() != null ? ex.getMessage() : "Upstream sync failed"));
    }
}
