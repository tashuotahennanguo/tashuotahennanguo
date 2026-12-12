package com.example.codingpet.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PetState {

    public static final int INITIAL_LEVEL = 1;
    public static final int INITIAL_HUNGER = 80;
    public static final int INITIAL_HEALTH = 100;
    public static final int MAX_STAT = 100;
    public static final int MIN_STAT = 0;
    public static final String DEFAULT_BUBBLE_TEXT = "主人，今天也要元气满满地写代码哦！";

    private String username;
    private String name;
    private int level = INITIAL_LEVEL;
    private int exp = 0;
    private int nextLevelExp = calcNextLevelExp(INITIAL_LEVEL);
    private int hunger = INITIAL_HUNGER;
    private int health = INITIAL_HEALTH;
    private PetStatus status = PetStatus.NORMAL;
    private EvolutionForm evolutionForm = EvolutionForm.EGG;
    private Map<String, Integer> fileStats = new LinkedHashMap<>();
    private Instant lastSettledAt;
    private Instant starvedSince;
    private String lastBubbleText = DEFAULT_BUBBLE_TEXT;
    private List<String> recentCommitShas = new ArrayList<>();
    private List<FeedRecord> recentFeeders = new ArrayList<>();
    private List<Long> recentFeedIssueNumbers = new ArrayList<>();

    public PetState() {
    }

    public static PetState createDefault(String username, String name, Instant now) {
        PetState state = new PetState();
        state.username = username;
        state.name = name;
        state.level = INITIAL_LEVEL;
        state.exp = 0;
        state.nextLevelExp = calcNextLevelExp(INITIAL_LEVEL);
        state.hunger = INITIAL_HUNGER;
        state.health = INITIAL_HEALTH;
        state.status = PetStatus.NORMAL;
        state.evolutionForm = EvolutionForm.EGG;
        state.fileStats = new LinkedHashMap<>();
        state.lastSettledAt = now;
        state.starvedSince = null;
        state.lastBubbleText = DEFAULT_BUBBLE_TEXT;
        state.recentCommitShas = new ArrayList<>();
        state.recentFeeders = new ArrayList<>();
        state.recentFeedIssueNumbers = new ArrayList<>();
        return state;
    }

    public static int calcNextLevelExp(int level) {
        if (level < 1) {
            throw new IllegalArgumentException("level must be >= 1");
        }
        return Math.multiplyExact(level, 100);
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getLevel() {
        return level;
    }

    public void setLevel(int level) {
        this.level = level;
    }

    public int getExp() {
        return exp;
    }

    public void setExp(int exp) {
        this.exp = exp;
    }

    public int getNextLevelExp() {
        return nextLevelExp;
    }

    public void setNextLevelExp(int nextLevelExp) {
        this.nextLevelExp = nextLevelExp;
    }

    public int getHunger() {
        return hunger;
    }

    public void setHunger(int hunger) {
        this.hunger = hunger;
    }

    public int getHealth() {
        return health;
    }

    public void setHealth(int health) {
        this.health = health;
    }

    public PetStatus getStatus() {
        return status;
    }

    public void setStatus(PetStatus status) {
        this.status = status != null ? status : PetStatus.NORMAL;
    }

    public EvolutionForm getEvolutionForm() {
        return evolutionForm;
    }

    public void setEvolutionForm(EvolutionForm evolutionForm) {
        this.evolutionForm = evolutionForm != null ? evolutionForm : EvolutionForm.EGG;
    }

    public Map<String, Integer> getFileStats() {
        return fileStats;
    }

    public void setFileStats(Map<String, Integer> fileStats) {
        this.fileStats = fileStats != null ? new LinkedHashMap<>(fileStats) : new LinkedHashMap<>();
    }

    public Instant getLastSettledAt() {
        return lastSettledAt;
    }

    public void setLastSettledAt(Instant lastSettledAt) {
        this.lastSettledAt = lastSettledAt;
    }

    public Instant getStarvedSince() {
        return starvedSince;
    }

    public void setStarvedSince(Instant starvedSince) {
        this.starvedSince = starvedSince;
    }

    public String getLastBubbleText() {
        return lastBubbleText;
    }

    public void setLastBubbleText(String lastBubbleText) {
        this.lastBubbleText = lastBubbleText;
    }

    public List<String> getRecentCommitShas() {
        return recentCommitShas;
    }

    public void setRecentCommitShas(List<String> recentCommitShas) {
        this.recentCommitShas = recentCommitShas != null ? new ArrayList<>(recentCommitShas) : new ArrayList<>();
    }

    public List<FeedRecord> getRecentFeeders() {
        return recentFeeders;
    }

    public void setRecentFeeders(List<FeedRecord> recentFeeders) {
        this.recentFeeders = recentFeeders != null ? new ArrayList<>(recentFeeders) : new ArrayList<>();
    }

    public List<Long> getRecentFeedIssueNumbers() {
        return recentFeedIssueNumbers;
    }

    public void setRecentFeedIssueNumbers(List<Long> recentFeedIssueNumbers) {
        this.recentFeedIssueNumbers = recentFeedIssueNumbers != null
                ? new ArrayList<>(recentFeedIssueNumbers)
                : new ArrayList<>();
    }
}
