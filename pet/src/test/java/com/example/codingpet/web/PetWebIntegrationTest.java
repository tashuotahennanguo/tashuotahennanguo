package com.example.codingpet.web;

import com.example.codingpet.cli.GithubActionsRunner;
import com.example.codingpet.domain.CommitEvent;
import com.example.codingpet.domain.PetState;
import com.example.codingpet.domain.PetStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("web")
@Import(PetWebIntegrationTest.FixedClockConfig.class)
class PetWebIntegrationTest {

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final Instant FIXED_DAYTIME = ZonedDateTime.of(2026, 12, 13, 14, 0, 0, 0, SHANGHAI).toInstant();

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(FIXED_DAYTIME, SHANGHAI);
        }
    }

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        registry.add("pet.state-file-path", () -> tempDir.resolve("pet-state.json").toString());
        registry.add("pet.username", () -> "demo");
    }

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    @DisplayName("Web 模式不装配 CLI Runner 且完整支持 SVG 预览与 POST 提交实时更新")
    void endToEndWebFlow_reflectsCommitEventsInRenderedSvg() {
        assertThat(applicationContext.getBeansOfType(GithubActionsRunner.class)).isEmpty();
        // 1. 首次访问预览 SVG，自动初始化默认宠物
        ResponseEntity<String> initialResp = restTemplate.getForEntity("/api/v1/pet/demo.svg", String.class);
        assertThat(initialResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(initialResp.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE))
                .containsIgnoringCase("image/svg+xml")
                .containsIgnoringCase("utf-8");
        assertThat(initialResp.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL))
                .isEqualTo("no-cache, no-store, must-revalidate, max-age=0");
        assertThat(initialResp.getBody())
                .startsWith("<svg")
                .contains("Java酱")
                .contains("Lv.1")
                .contains("80/100")
                .contains("✨ 正常运转");

        // 2. POST 模拟白天单测提交
        CommitEvent testCommit = new CommitEvent(
                "e2e-sha-1",
                FIXED_DAYTIME.plusSeconds(60),
                35,
                5,
                List.of("src/test/java/OrderServiceTest.java"),
                false
        );
        ResponseEntity<PetState> postTestResp = restTemplate.postForEntity("/api/v1/events/commit", testCommit, PetState.class);
        assertThat(postTestResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(postTestResp.getBody()).isNotNull();
        assertThat(postTestResp.getBody().getStatus()).isEqualTo(PetStatus.HAPPY);
        assertThat(postTestResp.getBody().getHunger()).isEqualTo(95);
        assertThat(postTestResp.getBody().getExp()).isEqualTo(20);

        // 3. 再次拉取 SVG 验证状态与文案实时更新
        ResponseEntity<String> happySvgResp = restTemplate.getForEntity("/api/v1/pet/demo.svg", String.class);
        assertThat(happySvgResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(happySvgResp.getBody())
                .contains("🎉 开心写码")
                .contains("95/100")
                .contains("20/100")
                .contains("写了单测，安全感满满！");

        // 4. POST 模拟 CI 失败提交，验证 SVG 切至线上着火状态
        CommitEvent ciFailCommit = new CommitEvent(
                "e2e-sha-2",
                FIXED_DAYTIME.plusSeconds(180),
                12,
                3,
                List.of("src/main/java/PaymentService.java"),
                true
        );
        ResponseEntity<PetState> postFailResp = restTemplate.postForEntity("/api/v1/events/commit", ciFailCommit, PetState.class);
        assertThat(postFailResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(postFailResp.getBody()).isNotNull();
        assertThat(postFailResp.getBody().getStatus()).isEqualTo(PetStatus.SICK);
        assertThat(postFailResp.getBody().getHealth()).isEqualTo(80);

        ResponseEntity<String> sickSvgResp = restTemplate.getForEntity("/api/v1/pet/demo.svg", String.class);
        assertThat(sickSvgResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(sickSvgResp.getBody())
                .contains("🔥 线上着火")
                .contains("80/100")
                .contains("构建红了！快救火！");
    }
}
