package com.example.codingpet.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

import java.time.ZoneId;

@ConfigurationProperties(prefix = "pet")
public class PetProperties {

    private String username = "tashuotahennanguo";
    private String petName = "Java酱";
    private String timezone = "Asia/Shanghai";
    private String stateFilePath = "./data/pet-state.json";
    private String svgOutputPath = "./assets/pet-dark.svg";
    private String lightSvgOutputPath = "";
    private String readmePath = "";
    private String githubApiBaseUrl = "https://api.github.com";
    private String githubToken = "";
    private FeedProperties feed = new FeedProperties();

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPetName() {
        return petName;
    }

    public void setPetName(String petName) {
        this.petName = petName;
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public String getStateFilePath() {
        return stateFilePath;
    }

    public void setStateFilePath(String stateFilePath) {
        this.stateFilePath = stateFilePath;
    }

    public String getSvgOutputPath() {
        return svgOutputPath;
    }

    public void setSvgOutputPath(String svgOutputPath) {
        this.svgOutputPath = svgOutputPath;
    }

    public String getLightSvgOutputPath() {
        return lightSvgOutputPath;
    }

    public void setLightSvgOutputPath(String lightSvgOutputPath) {
        this.lightSvgOutputPath = lightSvgOutputPath;
    }

    public String getReadmePath() {
        return readmePath;
    }

    public void setReadmePath(String readmePath) {
        this.readmePath = readmePath;
    }

    public String getGithubApiBaseUrl() {
        return githubApiBaseUrl;
    }

    public void setGithubApiBaseUrl(String githubApiBaseUrl) {
        this.githubApiBaseUrl = githubApiBaseUrl;
    }

    public String getGithubToken() {
        return githubToken;
    }

    public void setGithubToken(String githubToken) {
        this.githubToken = githubToken;
    }

    public FeedProperties getFeed() {
        return feed;
    }

    public void setFeed(FeedProperties feed) {
        this.feed = feed != null ? feed : new FeedProperties();
    }

    public ZoneId resolveZoneId() {
        return StringUtils.hasText(timezone) ? ZoneId.of(timezone.trim()) : ZoneId.of("Asia/Shanghai");
    }

    public static class FeedProperties {
        private String actor = "";
        private String item = "";
        private long issueNumber = 0L;

        public String getActor() {
            return actor;
        }

        public void setActor(String actor) {
            this.actor = actor != null ? actor : "";
        }

        public String getItem() {
            return item;
        }

        public void setItem(String item) {
            this.item = item != null ? item : "";
        }

        public long getIssueNumber() {
            return issueNumber;
        }

        public void setIssueNumber(long issueNumber) {
            this.issueNumber = issueNumber;
        }

        public boolean isActive() {
            return StringUtils.hasText(actor);
        }
    }

    @Override
    public String toString() {
        return "PetProperties{"
                + "username='" + username + '\''
                + ", petName='" + petName + '\''
                + ", timezone='" + timezone + '\''
                + ", stateFilePath='" + stateFilePath + '\''
                + ", svgOutputPath='" + svgOutputPath + '\''
                + ", lightSvgOutputPath='" + lightSvgOutputPath + '\''
                + ", readmePath='" + readmePath + '\''
                + ", githubToken='" + (StringUtils.hasText(githubToken) ? "***" : "") + '\''
                + '}';
    }
}
