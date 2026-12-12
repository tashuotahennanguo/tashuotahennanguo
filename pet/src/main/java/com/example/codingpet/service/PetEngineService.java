package com.example.codingpet.service;

import com.example.codingpet.config.PetProperties;
import com.example.codingpet.domain.CommitEvent;
import com.example.codingpet.domain.EvolutionForm;
import com.example.codingpet.domain.FeedItem;
import com.example.codingpet.domain.FeedRecord;
import com.example.codingpet.domain.PetState;
import com.example.codingpet.domain.PetStatus;
import com.example.codingpet.repository.PetRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class PetEngineService {

    static final int MAX_RECENT_COMMIT_SHAS = 50;
    static final int MAX_RECENT_FEEDERS = 8;
    static final int MAX_RECENT_FEED_ISSUES = 50;
    static final int MAX_ACTOR_LENGTH = 39;

    static final int HUNGER_REWARD = 15;
    static final int EXP_REWARD = 20;
    static final int SNACK_HUNGER_REWARD = 20;
    static final int SNACK_EXP_REWARD = 10;
    static final int COFFEE_HEALTH_REWARD = 15;
    static final int COFFEE_HUNGER_REWARD = 10;
    static final int COFFEE_EXP_REWARD = 10;

    static final int UNIT_TEST_HEALTH_BONUS = 10;
    static final int LATE_NIGHT_HEALTH_PENALTY = 10;
    static final int CI_FAILURE_HEALTH_PENALTY = 20;
    static final long GIANT_COMMIT_LINE_THRESHOLD = 1000L;
    static final long DECAY_INTERVAL_HOURS = 6L;
    static final int DECAY_HUNGER_STEP = 5;
    static final int HUNGRY_THRESHOLD = 20;
    static final Duration RUNAWAY_STARVED_DURATION = Duration.ofHours(24);
    static final int EVOLUTION_UNLOCK_LEVEL = 10;
    static final LocalTime LATE_NIGHT_END_EXCLUSIVE = LocalTime.of(5, 0);

    static final String BUBBLE_UNIT_TEST = "写了单测，安全感满满！";
    static final String BUBBLE_LATE_NIGHT = "凌晨还在写代码，注意头发！";
    static final String BUBBLE_GIANT_COMMIT = "单次改动破千行，又在堆屎山？";
    static final String BUBBLE_CI_FAILED = "构建红了！快救火！";
    static final String BUBBLE_RUNAWAY = "太久没写代码，我去别人家找饭吃了";
    static final String BUBBLE_NORMAL_COMMIT = "收到新提交，饱餐一顿继续干活！";

    private final PetRepository petRepository;
    private final PetProperties petProperties;
    private final Clock clock;

    // shortcut: 单机 ReentrantLock 序列化状态读写，扩展为数据库多实例部署时改用行锁或乐观锁
    private final ReentrantLock stateLock = new ReentrantLock();

    public PetEngineService(PetRepository petRepository, PetProperties petProperties, Clock clock) {
        this.petRepository = Objects.requireNonNull(petRepository, "petRepository must not be null");
        this.petProperties = Objects.requireNonNull(petProperties, "petProperties must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public PetState getPetState() {
        return getPetState(petProperties.getUsername());
    }

    public PetState getPetState(String username) {
        String targetUsername = resolveUsername(username);
        stateLock.lock();
        try {
            PetState state = petRepository.load(targetUsername);
            boolean changed = applyLazyDecay(state, clock.instant());
            if (changed) {
                petRepository.save(state);
            }
            return state;
        } finally {
            stateLock.unlock();
        }
    }

    public PetState processCommit(CommitEvent event) {
        return processCommit(petProperties.getUsername(), event);
    }

    public PetState processCommit(String username, CommitEvent event) {
        Objects.requireNonNull(event, "commitEvent must not be null");
        if (!StringUtils.hasText(event.commitSha())) {
            throw new IllegalArgumentException("commitSha must not be blank");
        }
        String sha = event.commitSha().trim();
        String targetUsername = resolveUsername(username);

        stateLock.lock();
        try {
            PetState state = petRepository.load(targetUsername);
            if (state.getRecentCommitShas().contains(sha)) {
                return state;
            }

            Instant effectiveTime = event.timestamp() != null ? event.timestamp() : clock.instant();
            applyLazyDecay(state, effectiveTime);

            recordCommitSha(state, sha);
            updateFileStats(state, event.changedFiles());

            state.setHunger(clampStat(state.getHunger() + HUNGER_REWARD));
            state.setStarvedSince(null);
            boolean leveledUp = addExpAndLevelUp(state, EXP_REWARD);
            updateEvolutionForm(state);

            boolean hasUnitTest = containsUnitTestFile(event.changedFiles());
            boolean lateNight = isLateNight(effectiveTime, petProperties.resolveZoneId());
            boolean giantCommit = ((long) event.addedLines() + (long) event.deletedLines()) > GIANT_COMMIT_LINE_THRESHOLD;
            boolean ciFailed = event.ciFailed();

            if (hasUnitTest) {
                state.setHealth(clampStat(state.getHealth() + UNIT_TEST_HEALTH_BONUS));
            }
            if (lateNight) {
                state.setHealth(clampStat(state.getHealth() - LATE_NIGHT_HEALTH_PENALTY));
            }
            if (ciFailed) {
                state.setHealth(clampStat(state.getHealth() - CI_FAILURE_HEALTH_PENALTY));
            }

            state.setStatus(resolveCommitStatus(ciFailed, lateNight, hasUnitTest, leveledUp, state.getHunger()));
            state.setLastBubbleText(resolveCommitBubble(ciFailed, lateNight, giantCommit, hasUnitTest, leveledUp, state.getLevel()));

            if (state.getLastSettledAt() == null || effectiveTime.isAfter(state.getLastSettledAt())) {
                state.setLastSettledAt(effectiveTime);
            }

            petRepository.save(state);
            return state;
        } finally {
            stateLock.unlock();
        }
    }

    /**
     * 处理访客通过 GitHub Issue 发起的投喂互动：
     * - SNACK（🍖 投喂零食）：饱食度 +20、经验 +10、唤醒离家出走宠物并切换为开心状态
     * - COFFEE（☕ 递一杯咖啡）：健康值 +15、饱食度 +10、经验 +10、驱散熬夜疲惫并切换为开心状态
     * 同一正数 issueNumber 具备幂等防重保护。
     */
    public PetState processFeed(String username, String actor, FeedItem item, long issueNumber) {
        Objects.requireNonNull(item, "feedItem must not be null");
        String cleanActor = sanitizeActor(actor);
        if (!StringUtils.hasText(cleanActor)) {
            throw new IllegalArgumentException("feed actor must not be blank");
        }
        String targetUsername = resolveUsername(username);

        stateLock.lock();
        try {
            PetState state = petRepository.load(targetUsername);
            if (issueNumber > 0 && state.getRecentFeedIssueNumbers().contains(issueNumber)) {
                return state;
            }

            Instant now = clock.instant();
            applyLazyDecay(state, now);

            boolean leveledUp;
            if (item == FeedItem.COFFEE) {
                state.setHealth(clampStat(state.getHealth() + COFFEE_HEALTH_REWARD));
                state.setHunger(clampStat(state.getHunger() + COFFEE_HUNGER_REWARD));
                leveledUp = addExpAndLevelUp(state, COFFEE_EXP_REWARD);
            } else {
                state.setHunger(clampStat(state.getHunger() + SNACK_HUNGER_REWARD));
                leveledUp = addExpAndLevelUp(state, SNACK_EXP_REWARD);
            }

            state.setStarvedSince(null);
            updateEvolutionForm(state);
            state.setStatus(PetStatus.HAPPY);
            state.setLastBubbleText(resolveFeedBubble(cleanActor, item, leveledUp, state.getLevel()));

            recordFeedInteraction(state, new FeedRecord(cleanActor, item, now, issueNumber));
            if (issueNumber > 0) {
                recordFeedIssueNumber(state, issueNumber);
            }

            if (state.getLastSettledAt() == null || now.isAfter(state.getLastSettledAt())) {
                state.setLastSettledAt(now);
            }

            petRepository.save(state);
            return state;
        } finally {
            stateLock.unlock();
        }
    }

    /**
     * 基于时间差执行惰性衰减结算：
     * 每经过 6 小时饱食度 -5（未满 6 小时的余数时间会被保留，避免高频刷新或定时同步吞掉衰减进度）；
     * 当 hunger == 0 且持续超过 24 小时转为 RUNAWAY；当 0 < hunger <= 20 转为 HUNGRY。
     *
     * @return 状态是否有任何字段发生变化
     */
    public boolean applyLazyDecay(PetState state, Instant now) {
        Objects.requireNonNull(state, "state must not be null");
        Objects.requireNonNull(now, "now must not be null");

        int oldHunger = state.getHunger();
        PetStatus oldStatus = state.getStatus();
        Instant oldSettledAt = state.getLastSettledAt();
        Instant oldStarvedSince = state.getStarvedSince();
        String oldBubble = state.getLastBubbleText();

        if (state.getLastSettledAt() == null) {
            state.setLastSettledAt(now);
            evaluateHungerStatus(state, now, false);
            return true;
        }

        if (!now.isAfter(state.getLastSettledAt())) {
            return false;
        }

        boolean hungerDecayed = false;
        long elapsedHours = Duration.between(state.getLastSettledAt(), now).toHours();

        if (state.getHunger() > 0) {
            long decaySteps = elapsedHours / DECAY_INTERVAL_HOURS;
            if (decaySteps > 0) {
                int currentHunger = state.getHunger();
                long stepsToZero = (currentHunger + DECAY_HUNGER_STEP - 1L) / DECAY_HUNGER_STEP;
                hungerDecayed = true;

                if (decaySteps >= stepsToZero) {
                    state.setHunger(0);
                    Instant reachedZeroAt = state.getLastSettledAt()
                            .plus(Duration.ofHours(stepsToZero * DECAY_INTERVAL_HOURS));
                    state.setStarvedSince(reachedZeroAt);
                    state.setLastSettledAt(now);
                } else {
                    state.setHunger(currentHunger - (int) (decaySteps * DECAY_HUNGER_STEP));
                    state.setLastSettledAt(state.getLastSettledAt()
                            .plus(Duration.ofHours(decaySteps * DECAY_INTERVAL_HOURS)));
                }
            }
        } else {
            if (state.getStarvedSince() == null) {
                state.setStarvedSince(state.getLastSettledAt());
            }
            state.setLastSettledAt(now);
        }

        evaluateHungerStatus(state, now, hungerDecayed);

        return oldHunger != state.getHunger()
                || oldStatus != state.getStatus()
                || !Objects.equals(oldSettledAt, state.getLastSettledAt())
                || !Objects.equals(oldStarvedSince, state.getStarvedSince())
                || !Objects.equals(oldBubble, state.getLastBubbleText());
    }

    private void evaluateHungerStatus(PetState state, Instant now, boolean hungerDecayed) {
        if (state.getHunger() == 0) {
            Instant starvedSince = state.getStarvedSince() != null ? state.getStarvedSince() : now;
            if (Duration.between(starvedSince, now).compareTo(RUNAWAY_STARVED_DURATION) > 0) {
                state.setStatus(PetStatus.RUNAWAY);
                state.setLastBubbleText(BUBBLE_RUNAWAY);
            } else if (hungerDecayed || isPassiveHealthyStatus(state.getStatus())) {
                state.setStatus(PetStatus.HUNGRY);
            }
            return;
        }

        if (state.getHunger() <= HUNGRY_THRESHOLD
                && (hungerDecayed || isPassiveHealthyStatus(state.getStatus()))) {
            state.setStatus(PetStatus.HUNGRY);
        }
    }

    private boolean isPassiveHealthyStatus(PetStatus status) {
        return status == PetStatus.NORMAL || status == PetStatus.HAPPY;
    }

    private void recordCommitSha(PetState state, String sha) {
        List<String> recentShas = state.getRecentCommitShas();
        recentShas.add(sha);
        while (recentShas.size() > MAX_RECENT_COMMIT_SHAS) {
            recentShas.remove(0);
        }
    }

    private void recordFeedInteraction(PetState state, FeedRecord record) {
        List<FeedRecord> feeders = state.getRecentFeeders();
        feeders.add(0, record);
        while (feeders.size() > MAX_RECENT_FEEDERS) {
            feeders.remove(feeders.size() - 1);
        }
    }

    private void recordFeedIssueNumber(PetState state, long issueNumber) {
        List<Long> issueNumbers = state.getRecentFeedIssueNumbers();
        issueNumbers.add(issueNumber);
        while (issueNumbers.size() > MAX_RECENT_FEED_ISSUES) {
            issueNumbers.remove(0);
        }
    }

    private void updateFileStats(PetState state, List<String> changedFiles) {
        Map<String, Integer> stats = state.getFileStats();
        for (String path : changedFiles) {
            String ext = extractExtension(path);
            if (ext != null) {
                stats.merge(ext, 1, Integer::sum);
            }
        }
    }

    private boolean addExpAndLevelUp(PetState state, int gainedExp) {
        int originalLevel = state.getLevel();
        int exp = Math.addExact(state.getExp(), gainedExp);
        int level = Math.max(1, state.getLevel());
        int nextLevelExp = state.getNextLevelExp() > 0 ? state.getNextLevelExp() : PetState.calcNextLevelExp(level);

        while (exp >= nextLevelExp) {
            exp -= nextLevelExp;
            level = Math.incrementExact(level);
            nextLevelExp = PetState.calcNextLevelExp(level);
        }

        state.setLevel(level);
        state.setExp(exp);
        state.setNextLevelExp(nextLevelExp);
        return level > originalLevel;
    }

    private void updateEvolutionForm(PetState state) {
        if (state.getLevel() < EVOLUTION_UNLOCK_LEVEL) {
            state.setEvolutionForm(EvolutionForm.EGG);
            return;
        }

        Map<String, Integer> stats = state.getFileStats();
        int javaCount = stats.getOrDefault("java", 0);
        int dbCount = stats.getOrDefault("sql", 0) + stats.getOrDefault("xml", 0);
        int docCount = stats.getOrDefault("md", 0) + stats.getOrDefault("markdown", 0);

        if (javaCount == 0 && dbCount == 0 && docCount == 0) {
            state.setEvolutionForm(EvolutionForm.EGG);
        } else if (javaCount >= dbCount && javaCount >= docCount) {
            state.setEvolutionForm(EvolutionForm.COFFEE_KNIGHT);
        } else if (dbCount >= docCount) {
            state.setEvolutionForm(EvolutionForm.DB_CAT);
        } else {
            state.setEvolutionForm(EvolutionForm.DOC_MASTER);
        }
    }

    private boolean containsUnitTestFile(List<String> changedFiles) {
        for (String path : changedFiles) {
            String fileName = extractFileName(path);
            if (fileName.endsWith("Test.java") || fileName.endsWith("Spec.java")) {
                return true;
            }
        }
        return false;
    }

    private boolean isLateNight(Instant commitTime, ZoneId zoneId) {
        LocalTime localTime = commitTime.atZone(zoneId).toLocalTime();
        return localTime.isBefore(LATE_NIGHT_END_EXCLUSIVE);
    }

    private PetStatus resolveCommitStatus(
            boolean ciFailed,
            boolean lateNight,
            boolean hasUnitTest,
            boolean leveledUp,
            int hunger
    ) {
        if (ciFailed) {
            return PetStatus.SICK;
        }
        if (lateNight) {
            return PetStatus.TIRED;
        }
        if (hunger <= HUNGRY_THRESHOLD) {
            return PetStatus.HUNGRY;
        }
        if (hasUnitTest || leveledUp) {
            return PetStatus.HAPPY;
        }
        return PetStatus.NORMAL;
    }

    private String resolveCommitBubble(
            boolean ciFailed,
            boolean lateNight,
            boolean giantCommit,
            boolean hasUnitTest,
            boolean leveledUp,
            int currentLevel
    ) {
        if (ciFailed) {
            return BUBBLE_CI_FAILED;
        }
        if (lateNight) {
            return BUBBLE_LATE_NIGHT;
        }
        if (giantCommit) {
            return BUBBLE_GIANT_COMMIT;
        }
        if (hasUnitTest) {
            return BUBBLE_UNIT_TEST;
        }
        if (leveledUp) {
            return "叮！升级到 Lv." + currentLevel + " 啦！";
        }
        return BUBBLE_NORMAL_COMMIT;
    }

    private static String resolveFeedBubble(String actor, FeedItem item, boolean leveledUp, int currentLevel) {
        if (leveledUp) {
            return "谢谢 @" + actor + " 投喂，升级到 Lv." + currentLevel + " 啦！";
        }
        if (item == FeedItem.COFFEE) {
            return "干了 @" + actor + " 的咖啡，满血写代码！";
        }
        return "收到 @" + actor + " 的零食，开心贴贴！";
    }

    static String sanitizeActor(String rawActor) {
        if (!StringUtils.hasText(rawActor)) {
            return "";
        }
        String trimmed = rawActor.trim();
        while (trimmed.startsWith("@")) {
            trimmed = trimmed.substring(1);
        }
        StringBuilder sb = new StringBuilder(Math.min(trimmed.length(), MAX_ACTOR_LENGTH));
        for (int i = 0; i < trimmed.length() && sb.length() < MAX_ACTOR_LENGTH; i++) {
            char ch = trimmed.charAt(i);
            if ((ch >= 'a' && ch <= 'z')
                    || (ch >= 'A' && ch <= 'Z')
                    || (ch >= '0' && ch <= '9')
                    || ch == '-'
                    || ch == '_') {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    private String resolveUsername(String username) {
        return StringUtils.hasText(username) ? username.trim() : petProperties.getUsername();
    }

    private static int clampStat(int value) {
        return Math.max(PetState.MIN_STAT, Math.min(PetState.MAX_STAT, value));
    }

    private static String extractFileName(String path) {
        if (!StringUtils.hasText(path)) {
            return "";
        }
        String trimmed = path.trim();
        int lastSlash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        return lastSlash >= 0 ? trimmed.substring(lastSlash + 1) : trimmed;
    }

    private static String extractExtension(String path) {
        String fileName = extractFileName(path);
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex == fileName.length() - 1) {
            return null;
        }
        return fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }
}
