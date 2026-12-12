package com.example.codingpet.repository;

import com.example.codingpet.config.PetProperties;
import com.example.codingpet.domain.EvolutionForm;
import com.example.codingpet.domain.PetState;
import com.example.codingpet.domain.PetStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonFilePetRepositoryTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-12T08:00:00Z");

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("文件不存在时自动创建父目录并初始化默认宠物状态")
    void load_whenFileDoesNotExist_initializesAndPersistsDefaultPet() {
        Path nestedPath = tempDir.resolve("data/nested/pet-state.json");
        JsonFilePetRepository repository = createRepository(nestedPath);

        PetState state = repository.load("octocat");

        assertThat(Files.exists(nestedPath)).isTrue();
        assertThat(state.getUsername()).isEqualTo("octocat");
        assertThat(state.getName()).isEqualTo("Java酱");
        assertThat(state.getLevel()).isEqualTo(1);
        assertThat(state.getExp()).isZero();
        assertThat(state.getNextLevelExp()).isEqualTo(100);
        assertThat(state.getHunger()).isEqualTo(80);
        assertThat(state.getHealth()).isEqualTo(100);
        assertThat(state.getStatus()).isEqualTo(PetStatus.NORMAL);
        assertThat(state.getEvolutionForm()).isEqualTo(EvolutionForm.EGG);
        assertThat(state.getLastSettledAt()).isEqualTo(FIXED_NOW);
        assertThat(state.getStarvedSince()).isNull();
        assertThat(state.getFileStats()).isEmpty();
        assertThat(state.getRecentCommitShas()).isEmpty();
    }

    @Test
    @DisplayName("传入空白用户名时回退使用配置的默认用户名")
    void load_whenUsernameBlank_fallsBackToConfiguredUsername() {
        Path statePath = tempDir.resolve("pet-state.json");
        JsonFilePetRepository repository = createRepository(statePath);

        PetState state = repository.load("   ");

        assertThat(state.getUsername()).isEqualTo("default-dev");
    }

    @Test
    @DisplayName("保存并重新读取时完整保留全部领域字段与时间戳")
    void saveAndLoad_whenStateUpdated_roundTripsAllFieldsAccurately() {
        Path statePath = tempDir.resolve("data/pet-state.json");
        JsonFilePetRepository repository = createRepository(statePath);

        PetState state = PetState.createDefault("alice", "Java酱", FIXED_NOW);
        state.setLevel(10);
        state.setExp(45);
        state.setNextLevelExp(1000);
        state.setHunger(0);
        state.setHealth(70);
        state.setStatus(PetStatus.HUNGRY);
        state.setEvolutionForm(EvolutionForm.COFFEE_KNIGHT);
        state.setFileStats(Map.of("java", 18, "sql", 3));
        state.setRecentCommitShas(List.of("sha-1", "sha-2"));
        state.setStarvedSince(FIXED_NOW.minusSeconds(3600));
        state.setLastBubbleText("好饿呀");

        repository.save(state);
        PetState reloaded = repository.load("alice");

        assertThat(reloaded.getUsername()).isEqualTo("alice");
        assertThat(reloaded.getLevel()).isEqualTo(10);
        assertThat(reloaded.getExp()).isEqualTo(45);
        assertThat(reloaded.getNextLevelExp()).isEqualTo(1000);
        assertThat(reloaded.getHunger()).isZero();
        assertThat(reloaded.getHealth()).isEqualTo(70);
        assertThat(reloaded.getStatus()).isEqualTo(PetStatus.HUNGRY);
        assertThat(reloaded.getEvolutionForm()).isEqualTo(EvolutionForm.COFFEE_KNIGHT);
        assertThat(reloaded.getFileStats()).containsExactlyInAnyOrderEntriesOf(Map.of("java", 18, "sql", 3));
        assertThat(reloaded.getRecentCommitShas()).containsExactly("sha-1", "sha-2");
        assertThat(reloaded.getLastSettledAt()).isEqualTo(FIXED_NOW);
        assertThat(reloaded.getStarvedSince()).isEqualTo(FIXED_NOW.minusSeconds(3600));
        assertThat(reloaded.getLastBubbleText()).isEqualTo("好饿呀");
    }

    @Test
    @DisplayName("状态文件损坏时抛出带根因的 IllegalStateException 而不静默覆盖")
    void load_whenJsonCorrupted_throwsIllegalStateExceptionWithCause() throws IOException {
        Path statePath = tempDir.resolve("pet-state.json");
        Files.writeString(statePath, "{broken-json");
        JsonFilePetRepository repository = createRepository(statePath);

        assertThatThrownBy(() -> repository.load("alice"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Failed to load pet state")
                .hasCauseInstanceOf(IOException.class);
    }

    private JsonFilePetRepository createRepository(Path stateFilePath) {
        PetProperties properties = new PetProperties();
        properties.setUsername("default-dev");
        properties.setPetName("Java酱");
        properties.setStateFilePath(stateFilePath.toString());
        return new JsonFilePetRepository(
                properties,
                new ObjectMapper(),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }
}
