package com.example.codingpet.service;

import com.example.codingpet.config.PetProperties;
import com.example.codingpet.domain.CommitEvent;
import com.example.codingpet.domain.EvolutionForm;
import com.example.codingpet.domain.FeedItem;
import com.example.codingpet.domain.PetState;
import com.example.codingpet.domain.PetStatus;
import com.example.codingpet.repository.PetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PetEngineServiceTest {

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final Instant BASE_TIME = ZonedDateTime.of(2026, 12, 12, 10, 0, 0, 0, SHANGHAI).toInstant();

    @Mock
    private PetRepository petRepository;

    private PetProperties petProperties;
    private PetEngineService engineService;

    @BeforeEach
    void setUp() {
        petProperties = new PetProperties();
        petProperties.setUsername("dev-user");
        petProperties.setPetName("Java酱");
        petProperties.setTimezone("Asia/Shanghai");
        engineService = new PetEngineService(petRepository, petProperties, Clock.fixed(BASE_TIME, SHANGHAI));
    }

    @Test
    @DisplayName("重复 commitSha 直接忽略且不修改状态也不触发保存")
    void processCommit_whenDuplicateSha_ignoresWithoutSaving() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.getRecentCommitShas().add("sha-dup");
        when(petRepository.load("dev-user")).thenReturn(state);

        CommitEvent duplicate = new CommitEvent(" sha-dup ", BASE_TIME.plusSeconds(60), 50, 10, List.of("App.java"), false);
        PetState result = engineService.processCommit(duplicate);

        assertThat(result.getExp()).isZero();
        assertThat(result.getHunger()).isEqualTo(80);
        verify(petRepository, never()).save(any());
    }

    @Test
    @DisplayName("空 commitSha 抛出参数异常且不触发读写")
    void processCommit_whenBlankSha_throwsIllegalArgumentException() {
        CommitEvent invalid = new CommitEvent("   ", BASE_TIME, 10, 0, List.of("App.java"), false);

        assertThatThrownBy(() -> engineService.processCommit(invalid))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("commitSha");
        verify(petRepository, never()).load(any());
        verify(petRepository, never()).save(any());
    }

    @Test
    @DisplayName("recentCommitShas 超过 50 条时淘汰最早记录，仅保留最近 50 条")
    void processCommit_whenMoreThan50Commits_retainsOnlyLatest50Shas() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        List<String> existingShas = new ArrayList<>();
        for (int i = 1; i <= 50; i++) {
            existingShas.add("sha-" + i);
        }
        state.setRecentCommitShas(existingShas);
        when(petRepository.load("dev-user")).thenReturn(state);

        CommitEvent commit51 = new CommitEvent("sha-51", BASE_TIME.plusSeconds(60), 5, 2, List.of("Main.java"), false);
        PetState result = engineService.processCommit(commit51);

        assertThat(result.getRecentCommitShas()).hasSize(50);
        assertThat(result.getRecentCommitShas()).doesNotContain("sha-1");
        assertThat(result.getRecentCommitShas().get(0)).isEqualTo("sha-2");
        assertThat(result.getRecentCommitShas().get(49)).isEqualTo("sha-51");
        verify(petRepository).save(state);
    }

    @Test
    @DisplayName("正常白天提交增加饱食度与经验，饱食度上限封顶 100")
    void processCommit_whenNormalCommit_increasesHungerWithCapAndAddsExp() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.setHunger(90);
        when(petRepository.load("dev-user")).thenReturn(state);

        CommitEvent event = new CommitEvent("sha-1", BASE_TIME.plusSeconds(30), 30, 10, List.of("src/main/java/App.java"), false);
        PetState result = engineService.processCommit(event);

        assertThat(result.getHunger()).isEqualTo(100);
        assertThat(result.getExp()).isEqualTo(20);
        assertThat(result.getLevel()).isEqualTo(1);
        assertThat(result.getStatus()).isEqualTo(PetStatus.NORMAL);
        assertThat(result.getFileStats()).containsEntry("java", 1);
        verify(petRepository).save(state);
    }

    @Test
    @DisplayName("包含 *Test.java 或 *Spec.java 时健康值 +10 封顶 100，并触发单测气泡")
    void processCommit_whenContainsUnitTestFiles_boostsHealthAndSetsHappyBubble() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.setHealth(85);
        when(petRepository.load("dev-user")).thenReturn(state);

        CommitEvent testEvent = new CommitEvent(
                "sha-test",
                BASE_TIME.plusSeconds(10),
                40,
                5,
                List.of("src/test/java/OrderServiceTest.java", "src\\test\\java\\OrderSpec.java"),
                false
        );
        PetState result = engineService.processCommit(testEvent);

        assertThat(result.getHealth()).isEqualTo(95);
        assertThat(result.getStatus()).isEqualTo(PetStatus.HAPPY);
        assertThat(result.getLastBubbleText()).isEqualTo("写了单测，安全感满满！");
    }

    @Test
    @DisplayName("非单测命名文件（如 TestHelper.java）不触发单测加分")
    void processCommit_whenTestHelperFileOnly_doesNotTriggerUnitTestBonus() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.setHealth(80);
        when(petRepository.load("dev-user")).thenReturn(state);

        CommitEvent event = new CommitEvent("sha-helper", BASE_TIME.plusSeconds(10), 20, 0, List.of("src/main/java/TestHelper.java"), false);
        PetState result = engineService.processCommit(event);

        assertThat(result.getHealth()).isEqualTo(80);
        assertThat(result.getStatus()).isEqualTo(PetStatus.NORMAL);
        assertThat(result.getLastBubbleText()).isNotEqualTo("写了单测，安全感满满！");
    }

    @Test
    @DisplayName("凌晨 00:00-04:59（按配置时区）提交触发 TIRED 并扣 10 健康值，05:00 不触发")
    void processCommit_whenLateNightBoundary_appliesTiredRuleAccurately() {
        Instant midnight = ZonedDateTime.of(2026, 12, 13, 0, 0, 0, 0, SHANGHAI).toInstant();
        PetState stateMidnight = PetState.createDefault("dev-user", "Java酱", midnight);
        when(petRepository.load("dev-user")).thenReturn(stateMidnight);

        PetState midnightResult = engineService.processCommit(
                new CommitEvent("sha-00", midnight, 10, 2, List.of("App.java"), false)
        );
        assertThat(midnightResult.getStatus()).isEqualTo(PetStatus.TIRED);
        assertThat(midnightResult.getHealth()).isEqualTo(90);
        assertThat(midnightResult.getLastBubbleText()).isEqualTo("凌晨还在写代码，注意头发！");

        Instant beforeFive = ZonedDateTime.of(2026, 12, 13, 4, 59, 59, 0, SHANGHAI).toInstant();
        PetState stateBeforeFive = PetState.createDefault("dev-user", "Java酱", beforeFive);
        when(petRepository.load("dev-user")).thenReturn(stateBeforeFive);

        PetState beforeFiveResult = engineService.processCommit(
                new CommitEvent("sha-0459", beforeFive, 10, 2, List.of("App.java"), false)
        );
        assertThat(beforeFiveResult.getStatus()).isEqualTo(PetStatus.TIRED);
        assertThat(beforeFiveResult.getHealth()).isEqualTo(90);

        Instant fiveAm = ZonedDateTime.of(2026, 12, 13, 5, 0, 0, 0, SHANGHAI).toInstant();
        PetState stateFiveAm = PetState.createDefault("dev-user", "Java酱", fiveAm);
        when(petRepository.load("dev-user")).thenReturn(stateFiveAm);

        PetState fiveAmResult = engineService.processCommit(
                new CommitEvent("sha-0500", fiveAm, 10, 2, List.of("App.java"), false)
        );
        assertThat(fiveAmResult.getStatus()).isEqualTo(PetStatus.NORMAL);
        assertThat(fiveAmResult.getHealth()).isEqualTo(100);
    }

    @Test
    @DisplayName("单次改动行数等于 1000 不触发吐槽，超过 1000 触发屎山文案且不发生整数溢出")
    void processCommit_whenLineCountBoundary_triggersGiantCommitOnlyAbove1000() {
        PetState state1000 = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        when(petRepository.load("dev-user")).thenReturn(state1000);

        PetState result1000 = engineService.processCommit(
                new CommitEvent("sha-1000", BASE_TIME, 600, 400, List.of("App.java"), false)
        );
        assertThat(result1000.getLastBubbleText()).isNotEqualTo("单次改动破千行，又在堆屎山？");

        PetState state1001 = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        when(petRepository.load("dev-user")).thenReturn(state1001);

        PetState result1001 = engineService.processCommit(
                new CommitEvent("sha-1001", BASE_TIME, 600, 401, List.of("App.java"), false)
        );
        assertThat(result1001.getLastBubbleText()).isEqualTo("单次改动破千行，又在堆屎山？");

        PetState stateOverflow = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        when(petRepository.load("dev-user")).thenReturn(stateOverflow);

        PetState resultOverflow = engineService.processCommit(
                new CommitEvent("sha-max", BASE_TIME, Integer.MAX_VALUE, 10, List.of("App.java"), false)
        );
        assertThat(resultOverflow.getLastBubbleText()).isEqualTo("单次改动破千行，又在堆屎山？");
    }

    @Test
    @DisplayName("CI 失败切换为 SICK 并扣 20 健康值（最低 0），且优先级高于熬夜、单测与千行吐槽")
    void processCommit_whenCiFailedCombinedWithOtherRules_prioritizesSickAndClampsHealth() {
        Instant twoAm = ZonedDateTime.of(2026, 12, 13, 2, 30, 0, 0, SHANGHAI).toInstant();
        PetState state = PetState.createDefault("dev-user", "Java酱", twoAm);
        state.setHealth(15);
        when(petRepository.load("dev-user")).thenReturn(state);

        CommitEvent disasterCommit = new CommitEvent(
                "sha-fire",
                twoAm,
                900,
                300,
                List.of("src/test/java/PaymentTest.java"),
                true
        );
        PetState result = engineService.processCommit(disasterCommit);

        assertThat(result.getHealth()).isZero();
        assertThat(result.getStatus()).isEqualTo(PetStatus.SICK);
        assertThat(result.getLastBubbleText()).isEqualTo("构建红了！快救火！");
    }

    @Test
    @DisplayName("经验达到升级阈值后升级并保留溢出经验，同时更新 nextLevelExp")
    void processCommit_whenExpReachesThreshold_levelsUpAndCarriesOverOverflowExp() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.setLevel(1);
        state.setExp(95);
        state.setNextLevelExp(100);
        when(petRepository.load("dev-user")).thenReturn(state);

        PetState result = engineService.processCommit(
                new CommitEvent("sha-lvl", BASE_TIME, 10, 5, List.of("App.java"), false)
        );

        assertThat(result.getLevel()).isEqualTo(2);
        assertThat(result.getExp()).isEqualTo(15);
        assertThat(result.getNextLevelExp()).isEqualTo(200);
        assertThat(result.getStatus()).isEqualTo(PetStatus.HAPPY);
    }

    @Test
    @DisplayName("Lv.10 前保持 EGG，达到 Lv.10 后按历史文件后缀占比决定进化形态")
    void processCommit_whenReachingLevel10_evolvesAccordingToDominantFileExtension() {
        PetState lv9State = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        lv9State.setLevel(9);
        lv9State.setExp(860);
        lv9State.setNextLevelExp(900);
        lv9State.setFileStats(new LinkedHashMap<>(Map.of("java", 20)));
        when(petRepository.load("dev-user")).thenReturn(lv9State);

        PetState stillLv9 = engineService.processCommit(
                new CommitEvent("sha-lv9", BASE_TIME, 5, 0, List.of("App.java"), false)
        );
        assertThat(stillLv9.getLevel()).isEqualTo(9);
        assertThat(stillLv9.getEvolutionForm()).isEqualTo(EvolutionForm.EGG);

        PetState evolveDbState = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        evolveDbState.setLevel(9);
        evolveDbState.setExp(880);
        evolveDbState.setNextLevelExp(900);
        evolveDbState.setFileStats(new LinkedHashMap<>(Map.of("java", 5, "sql", 4, "xml", 3)));
        when(petRepository.load("dev-user")).thenReturn(evolveDbState);

        PetState dbCat = engineService.processCommit(
                new CommitEvent("sha-db", BASE_TIME, 5, 0, List.of("db/init.SQL", "dir.v1/Makefile", ".gitignore"), false)
        );
        assertThat(dbCat.getLevel()).isEqualTo(10);
        assertThat(dbCat.getEvolutionForm()).isEqualTo(EvolutionForm.DB_CAT);
        assertThat(dbCat.getFileStats()).containsEntry("sql", 5).doesNotContainKeys("gitignore", "v1/makefile");

        PetState evolveDocState = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        evolveDocState.setLevel(9);
        evolveDocState.setExp(880);
        evolveDocState.setNextLevelExp(900);
        evolveDocState.setFileStats(new LinkedHashMap<>(Map.of("java", 2, "md", 8)));
        when(petRepository.load("dev-user")).thenReturn(evolveDocState);

        PetState docMaster = engineService.processCommit(
                new CommitEvent("sha-doc", BASE_TIME, 5, 0, List.of("README.md"), false)
        );
        assertThat(docMaster.getEvolutionForm()).isEqualTo(EvolutionForm.DOC_MASTER);

        PetState evolveJavaState = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        evolveJavaState.setLevel(9);
        evolveJavaState.setExp(880);
        evolveJavaState.setNextLevelExp(900);
        evolveJavaState.setFileStats(new LinkedHashMap<>(Map.of("java", 10, "md", 3)));
        when(petRepository.load("dev-user")).thenReturn(evolveJavaState);

        PetState coffeeKnight = engineService.processCommit(
                new CommitEvent("sha-java", BASE_TIME, 5, 0, List.of("Service.java"), false)
        );
        assertThat(coffeeKnight.getEvolutionForm()).isEqualTo(EvolutionForm.COFFEE_KNIGHT);
    }

    @Test
    @DisplayName("惰性衰减保留不足 6 小时的余数，避免每 2 小时高频刷新吞掉扣减")
    void applyLazyDecay_whenPolledEvery2Hours_preservesFractionalHoursUntil6HoursElapsed() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);

        assertThat(engineService.applyLazyDecay(state, BASE_TIME.plus(Duration.ofHours(2)))).isFalse();
        assertThat(state.getHunger()).isEqualTo(80);
        assertThat(state.getLastSettledAt()).isEqualTo(BASE_TIME);

        assertThat(engineService.applyLazyDecay(state, BASE_TIME.plus(Duration.ofHours(4)))).isFalse();
        assertThat(state.getHunger()).isEqualTo(80);

        assertThat(engineService.applyLazyDecay(state, BASE_TIME.plus(Duration.ofHours(6)))).isTrue();
        assertThat(state.getHunger()).isEqualTo(75);
        assertThat(state.getLastSettledAt()).isEqualTo(BASE_TIME.plus(Duration.ofHours(6)));

        assertThat(engineService.applyLazyDecay(state, BASE_TIME.plus(Duration.ofHours(14)))).isTrue();
        assertThat(state.getHunger()).isEqualTo(70);
        assertThat(state.getLastSettledAt()).isEqualTo(BASE_TIME.plus(Duration.ofHours(12)));
    }

    @Test
    @DisplayName("饱食度降至 20 时进入 HUNGRY；归零满 24 小时仍为 HUNGRY，超过 24 小时转为 RUNAWAY")
    void applyLazyDecay_whenHungerReachesZero_transitionsFromHungryToRunawayAfter24Hours() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.setHunger(25);

        engineService.applyLazyDecay(state, BASE_TIME.plus(Duration.ofHours(6)));
        assertThat(state.getHunger()).isEqualTo(20);
        assertThat(state.getStatus()).isEqualTo(PetStatus.HUNGRY);

        engineService.applyLazyDecay(state, BASE_TIME.plus(Duration.ofHours(30)));
        assertThat(state.getHunger()).isZero();
        assertThat(state.getStarvedSince()).isEqualTo(BASE_TIME.plus(Duration.ofHours(30)));
        assertThat(state.getStatus()).isEqualTo(PetStatus.HUNGRY);

        engineService.applyLazyDecay(state, BASE_TIME.plus(Duration.ofHours(54)));
        assertThat(state.getStatus()).isEqualTo(PetStatus.HUNGRY);

        engineService.applyLazyDecay(state, BASE_TIME.plus(Duration.ofHours(54)).plusSeconds(1));
        assertThat(state.getStatus()).isEqualTo(PetStatus.RUNAWAY);
        assertThat(state.getLastBubbleText()).isEqualTo("太久没写代码，我去别人家找饭吃了");
    }

    @Test
    @DisplayName("长时间未结算跨越多天时，准确回推饥饿归零时刻并一步判定 RUNAWAY")
    void applyLazyDecay_whenOfflineForMultipleDays_calculatesExactZeroTimeAndBecomesRunaway() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.setHunger(10);

        engineService.applyLazyDecay(state, BASE_TIME.plus(Duration.ofHours(37)));

        assertThat(state.getHunger()).isZero();
        assertThat(state.getStarvedSince()).isEqualTo(BASE_TIME.plus(Duration.ofHours(12)));
        assertThat(state.getStatus()).isEqualTo(PetStatus.RUNAWAY);
        assertThat(state.getLastBubbleText()).isEqualTo("太久没写代码，我去别人家找饭吃了");
    }

    @Test
    @DisplayName("离家出走后提交新代码可召回宠物，清除饥饿计时并转为 HUNGRY")
    void processCommit_whenPetIsRunaway_rescuesPetAndClearsStarvedSince() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.setHunger(0);
        state.setStatus(PetStatus.RUNAWAY);
        state.setStarvedSince(BASE_TIME.minus(Duration.ofHours(30)));
        when(petRepository.load("dev-user")).thenReturn(state);

        PetState result = engineService.processCommit(
                new CommitEvent("sha-return", BASE_TIME.plusSeconds(60), 20, 5, List.of("App.java"), false)
        );

        assertThat(result.getHunger()).isEqualTo(15);
        assertThat(result.getStarvedSince()).isNull();
        assertThat(result.getStatus()).isEqualTo(PetStatus.HUNGRY);
        verify(petRepository).save(state);
    }

    @Test
    @DisplayName("getPetState 在无状态变化时不落盘，在发生惰性衰减时落盘保存")
    void getPetState_savesOnlyWhenLazyDecayMutatesState() {
        Instant queryTime = BASE_TIME.plus(Duration.ofHours(2));
        PetEngineService serviceAt2h = new PetEngineService(petRepository, petProperties, Clock.fixed(queryTime, SHANGHAI));
        PetState freshState = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        when(petRepository.load("dev-user")).thenReturn(freshState);

        serviceAt2h.getPetState("dev-user");
        verify(petRepository, never()).save(any());

        Instant queryTimeAt6h = BASE_TIME.plus(Duration.ofHours(6));
        PetEngineService serviceAt6h = new PetEngineService(petRepository, petProperties, Clock.fixed(queryTimeAt6h, SHANGHAI));
        serviceAt6h.getPetState("dev-user");

        assertThat(freshState.getHunger()).isEqualTo(75);
        verify(petRepository).save(freshState);
    }

    @Test
    @DisplayName("时钟回拨或历史时间戳早于 lastSettledAt 时不衰减且不回退结算时间")
    void applyLazyDecay_whenNowIsBeforeLastSettledAt_doesNothing() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);

        boolean changed = engineService.applyLazyDecay(state, BASE_TIME.minus(Duration.ofHours(12)));

        assertThat(changed).isFalse();
        assertThat(state.getHunger()).isEqualTo(80);
        assertThat(state.getLastSettledAt()).isEqualTo(BASE_TIME);
    }

    @Test
    @DisplayName("访客投喂零食增加饱食度与经验、记录最新投喂榜并切换为 HAPPY 状态")
    void processFeed_whenSnackFed_boostsHungerAddsExpAndRecordsFeeder() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.setHunger(50);
        state.setStatus(PetStatus.HUNGRY);
        when(petRepository.load("dev-user")).thenReturn(state);

        PetState result = engineService.processFeed("dev-user", "@alice-dev", FeedItem.SNACK, 12L);

        assertThat(result.getHunger()).isEqualTo(70);
        assertThat(result.getExp()).isEqualTo(10);
        assertThat(result.getStatus()).isEqualTo(PetStatus.HAPPY);
        assertThat(result.getLastBubbleText()).contains("@alice-dev").contains("零食");
        assertThat(result.getRecentFeeders()).hasSize(1);
        assertThat(result.getRecentFeeders().get(0).actor()).isEqualTo("alice-dev");
        assertThat(result.getRecentFeeders().get(0).item()).isEqualTo(FeedItem.SNACK);
        assertThat(result.getRecentFeedIssueNumbers()).containsExactly(12L);
        verify(petRepository).save(state);
    }

    @Test
    @DisplayName("访客递咖啡恢复健康值与饱食度，触发升级时展示升级感谢气泡")
    void processFeed_whenCoffeeFedAndLevelsUp_restoresHealthAndUpdatesBubble() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.setHealth(70);
        state.setHunger(85);
        state.setExp(95);
        state.setStatus(PetStatus.TIRED);
        when(petRepository.load("dev-user")).thenReturn(state);

        PetState result = engineService.processFeed("dev-user", "bob_99", FeedItem.COFFEE, 25L);

        assertThat(result.getHealth()).isEqualTo(85);
        assertThat(result.getHunger()).isEqualTo(95);
        assertThat(result.getLevel()).isEqualTo(2);
        assertThat(result.getExp()).isEqualTo(5);
        assertThat(result.getStatus()).isEqualTo(PetStatus.HAPPY);
        assertThat(result.getLastBubbleText()).contains("@bob_99").contains("Lv.2");
        verify(petRepository).save(state);
    }

    @Test
    @DisplayName("同一 Issue 编号重复投喂时幂等忽略且不重复落盘")
    void processFeed_whenDuplicateIssueNumber_ignoresWithoutSaving() {
        PetState state = PetState.createDefault("dev-user", "Java酱", BASE_TIME);
        state.getRecentFeedIssueNumbers().add(42L);
        when(petRepository.load("dev-user")).thenReturn(state);

        PetState result = engineService.processFeed("dev-user", "alice", FeedItem.SNACK, 42L);

        assertThat(result.getExp()).isZero();
        assertThat(result.getRecentFeeders()).isEmpty();
        verify(petRepository, never()).save(any());
    }

    @Test
    @DisplayName("非法或含注入符号的访客用户名清洗后安全处理，清洗为空时抛出异常")
    void processFeed_sanitizesActorAndRejectsEmptySanitizedActor() {
        assertThat(PetEngineService.sanitizeActor("@evil<script>[x](http://a)")).isEqualTo("evilscriptxhttpa");
        assertThatThrownBy(() -> engineService.processFeed("dev-user", "@@@<>[]()", FeedItem.SNACK, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("actor");
    }
}
