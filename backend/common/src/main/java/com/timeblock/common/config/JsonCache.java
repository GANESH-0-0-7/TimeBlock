package com.timeblock.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Best-effort read-through cache. PostgreSQL stays the source of truth, so Redis errors are ignored. */
public class JsonCache {
    private static final Logger log = LoggerFactory.getLogger(JsonCache.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public JsonCache(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    public <T> T get(String key, Class<T> type, Supplier<T> loader) {
        try {
            String hit = redis.opsForValue().get(key);
            if (hit != null) return json.readValue(hit, type);
        } catch (Exception e) {
            log.debug("Cache read skipped: {}", e.getMessage());
        }
        T value = loader.get();
        try {
            redis.opsForValue().set(key, json.writeValueAsString(value), Duration.ofSeconds(60));
        } catch (Exception e) {
            log.debug("Cache write skipped: {}", e.getMessage());
        }
        return value;
    }

    public void evict(String key) {
        try {
            redis.delete(key);
        } catch (Exception e) {
            log.warn("Cache eviction failed for {}: {}", key, e.getMessage());
        }
    }
}
