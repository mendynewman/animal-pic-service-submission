package com.camunda.tam.animalpic.health;

import com.camunda.tam.animalpic.config.AppProperties;
import com.camunda.tam.animalpic.service.ImageService;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component("animalApi")
public class AnimalApiHealthIndicator implements HealthIndicator {
    private final ImageService imageService;
    private final AppProperties props;

    private volatile Instant lastChecked = Instant.EPOCH;
    private volatile boolean lastHealthy = true;

    public AnimalApiHealthIndicator(ImageService imageService, AppProperties props) {
        this.imageService = imageService;
        this.props = props;
    }

    @Override
    public Health health() {
        Instant now = Instant.now();
        if (now.isAfter(lastChecked.plusSeconds(props.getHealthCacheSeconds()))) {
            lastHealthy = imageService.probeProviders();
            lastChecked = now;
        }
        return lastHealthy
            ? Health.up().withDetail("providers", "reachable").withDetail("cachedAt", lastChecked.toString()).build()
            : Health.down().withDetail("providers", "unreachable").withDetail("cachedAt", lastChecked.toString()).build();
    }
}
