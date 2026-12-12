package com.example.codingpet;

import com.example.codingpet.cli.GithubActionsRunner;
import com.example.codingpet.config.PetProperties;
import com.example.codingpet.repository.PetRepository;
import com.example.codingpet.service.GithubEventFetcher;
import com.example.codingpet.service.PetEngineService;
import com.example.codingpet.service.SvgRendererService;
import com.example.codingpet.web.PetController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("cli")
class CodingPetApplicationTests {

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void overridePaths(DynamicPropertyRegistry registry) {
        registry.add("pet.state-file-path", () -> tempDir.resolve("data/pet-state.json").toString());
        registry.add("pet.svg-output-path", () -> tempDir.resolve("pet.svg").toString());
    }

    @MockBean
    private GithubEventFetcher githubEventFetcher;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private PetProperties petProperties;

    @Autowired
    private PetRepository petRepository;

    @Autowired
    private PetEngineService petEngineService;

    @Autowired
    private SvgRendererService svgRendererService;

    @Test
    @DisplayName("CLI 模式装配 GithubActionsRunner、隔离 Web Controller，并在启动时生成 pet.svg 与 pet-state.json")
    void contextLoadsInCliProfileAndExecutesRunner() throws Exception {
        assertThat(petProperties.getPetName()).isEqualTo("Java酱");
        assertThat(petProperties.getTimezone()).isEqualTo("Asia/Shanghai");
        assertThat(petRepository).isNotNull();
        assertThat(petEngineService).isNotNull();
        assertThat(svgRendererService).isNotNull();
        assertThat(applicationContext.getBeansOfType(PetController.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(GithubActionsRunner.class)).hasSize(1);

        Path generatedSvg = tempDir.resolve("pet.svg");
        Path generatedState = tempDir.resolve("data/pet-state.json");
        assertThat(Files.exists(generatedState)).isTrue();
        assertThat(Files.exists(generatedSvg)).isTrue();
        assertThat(Files.readString(generatedSvg, StandardCharsets.UTF_8))
                .startsWith("<svg")
                .contains("Java酱")
                .contains("</svg>");
    }
}
