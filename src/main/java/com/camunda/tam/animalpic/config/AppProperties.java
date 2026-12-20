package com.camunda.tam.animalpic.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {
    private String storageDir = "./data/images";
    private long maxImageBytes = 5_242_880L;
    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 7000;
    private int fetchRateLimitPerMinute = 30;
    private boolean allowStaleFallback = true;
    private int healthCacheSeconds = 30;
    private List<String> allowedHosts = List.of(
        "dog.ceo", "images.dog.ceo", "api.thecatapi.com", "cdn2.thecatapi.com", "randomfox.ca"
    );

    public String getStorageDir() { return storageDir; }
    public void setStorageDir(String storageDir) { this.storageDir = storageDir; }
    public long getMaxImageBytes() { return maxImageBytes; }
    public void setMaxImageBytes(long maxImageBytes) { this.maxImageBytes = maxImageBytes; }
    public int getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
    public int getReadTimeoutMs() { return readTimeoutMs; }
    public void setReadTimeoutMs(int readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }
    public int getFetchRateLimitPerMinute() { return fetchRateLimitPerMinute; }
    public void setFetchRateLimitPerMinute(int fetchRateLimitPerMinute) { this.fetchRateLimitPerMinute = fetchRateLimitPerMinute; }
    public boolean isAllowStaleFallback() { return allowStaleFallback; }
    public void setAllowStaleFallback(boolean allowStaleFallback) { this.allowStaleFallback = allowStaleFallback; }
    public int getHealthCacheSeconds() { return healthCacheSeconds; }
    public void setHealthCacheSeconds(int healthCacheSeconds) { this.healthCacheSeconds = healthCacheSeconds; }
    public List<String> getAllowedHosts() { return allowedHosts; }
    public void setAllowedHosts(List<String> allowedHosts) { this.allowedHosts = allowedHosts; }
}
