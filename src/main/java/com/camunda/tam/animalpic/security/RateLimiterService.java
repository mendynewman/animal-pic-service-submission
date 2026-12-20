package com.camunda.tam.animalpic.security;

import com.camunda.tam.animalpic.config.AppProperties;
import com.camunda.tam.animalpic.exception.RateLimitExceededException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimiterService {
    private final AppProperties props;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public RateLimiterService(AppProperties props) {
        this.props = props;
    }

    public void checkOrThrow(String key) {
        long now = Instant.now().getEpochSecond();
        long cutoff = now - 60;
        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() < cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= props.getFetchRateLimitPerMinute()) {
                throw new RateLimitExceededException("Rate limit exceeded");
            }
            timestamps.addLast(now);
        }
    }
}
