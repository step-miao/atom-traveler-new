package com.atomtraveler.cache;

import com.atomtraveler.config.AppProperties;
import com.atomtraveler.logging.LogSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * 统一 Redis 缓存层：
 * - JSON 外层 {schemaVersion, cachedAt, data}
 * - TTL 随机抖动、单值大小限制
 * - 并发回源互斥锁（SET NX PX + token + Lua 比较删除），等待有上限
 * - Redis 故障 fail-open，不把成功上游结果变成失败
 */
@Service
public class RedisCacheService {

    private static final Logger log = LoggerFactory.getLogger(RedisCacheService.class);
    private static final DefaultRedisScript<Long> RELEASE_LOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final CacheMetrics cacheMetrics;
    private final AppProperties properties;

    public RedisCacheService(StringRedisTemplate redisTemplate,
                             ObjectMapper objectMapper,
                             CacheMetrics cacheMetrics,
                             AppProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.cacheMetrics = cacheMetrics;
        this.properties = properties;
    }

    /**
     * 读取缓存，未命中时按需回源并写回。loader 返回 null 或不满足 cacheable 时不缓存。
     */
    public JsonNode getOrLoad(String business,
                              String cacheKey,
                              int schemaVersion,
                              Duration baseTtl,
                              Duration jitter,
                              Duration lockTtl,
                              Supplier<JsonNode> loader,
                              Predicate<JsonNode> cacheable) {
        long startNanos = System.nanoTime();
        JsonNode cached = readCached(business, cacheKey, schemaVersion);
        if (cached != null) {
            cacheMetrics.recordHit(business);
            log.info("cache hit",
                    kv("module", "cache"),
                    kv("event", "cache.hit"),
                    kv("result", "hit"),
                    kv("cache_business", business),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            return cached;
        }
        cacheMetrics.recordMiss(business);

        String lockKey = "lock:" + cacheKey;
        String token = UUID.randomUUID().toString();
        Boolean acquired = tryAcquireLock(business, lockKey, token, lockTtl);
        if (acquired == null) {
            // Redis 不可用：fail-open，直接回源
            log.warn("cache lock unavailable",
                    kv("module", "cache"),
                    kv("event", "cache.lock_unavailable"),
                    kv("result", "miss"),
                    kv("cache_business", business),
                    kv("error_code", "lock_unavailable"));
            return loadUpstream(business, cacheKey, schemaVersion, baseTtl, jitter, loader, cacheable, 0, startNanos);
        }
        if (Boolean.TRUE.equals(acquired)) {
            cacheMetrics.recordLockAcquire(business);
            try {
                JsonNode rechecked = readCached(business, cacheKey, schemaVersion);
                if (rechecked != null) {
                    cacheMetrics.recordHit(business);
                    log.info("cache hit",
                            kv("module", "cache"),
                            kv("event", "cache.hit"),
                            kv("result", "hit"),
                            kv("cache_business", business),
                            kv("lock_acquired", true),
                            kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
                    return rechecked;
                }
                return loadUpstream(business, cacheKey, schemaVersion, baseTtl, jitter, loader, cacheable, 0, startNanos);
            } finally {
                releaseLock(business, lockKey, token);
            }
        }

        // 未获得锁：在限定时间内轮询缓存
        long waitStart = System.nanoTime();
        long maxWaitMillis = properties.getCache().getLockWaitMaxMillis();
        long minInterval = properties.getCache().getLockWaitMinIntervalMillis();
        long maxInterval = properties.getCache().getLockWaitMaxIntervalMillis();
        int maxAttempts = properties.getCache().getLockWaitMaxAttempts();
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            long elapsed = (System.nanoTime() - waitStart) / 1_000_000L;
            if (elapsed >= maxWaitMillis) {
                break;
            }
            long interval = maxInterval > minInterval
                    ? minInterval + ThreadLocalRandom.current().nextLong(maxInterval - minInterval + 1)
                    : minInterval;
            long sleep = Math.max(1, Math.min(interval, maxWaitMillis - elapsed));
            try {
                Thread.sleep(sleep);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            }
            JsonNode waited = readCached(business, cacheKey, schemaVersion);
            if (waited != null) {
                long waitMillis = (System.nanoTime() - waitStart) / 1_000_000L;
                cacheMetrics.recordHit(business);
                cacheMetrics.recordLockWait(business, waitMillis);
                log.info("cache hit",
                        kv("module", "cache"),
                        kv("event", "cache.hit"),
                        kv("result", "hit"),
                        kv("cache_business", business),
                        kv("lock_wait_ms", waitMillis),
                        kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
                return waited;
            }
        }
        long waitMillis = (System.nanoTime() - waitStart) / 1_000_000L;
        cacheMetrics.recordLockWaitTimeout(business, waitMillis);
        log.warn("cache lock wait timeout",
                kv("module", "cache"),
                kv("event", "cache.lock_wait_timeout"),
                kv("result", "timeout"),
                kv("cache_business", business),
                kv("lock_wait_ms", waitMillis));
        // 等待超时后允许自行回源，避免无限阻塞
        return loadUpstream(business, cacheKey, schemaVersion, baseTtl, jitter, loader, cacheable, waitMillis, startNanos);
    }

    private JsonNode loadUpstream(String business,
                                  String cacheKey,
                                  int schemaVersion,
                                  Duration baseTtl,
                                  Duration jitter,
                                  Supplier<JsonNode> loader,
                                  Predicate<JsonNode> cacheable,
                                  long lockWaitMillis,
                                  long requestStartNanos) {
        long start = System.nanoTime();
        JsonNode data;
        try {
            data = loader.get();
        } catch (RuntimeException ex) {
            cacheMetrics.recordUpstreamError(business);
            log.warn("cache upstream failed",
                    kv("module", "cache"),
                    kv("event", "cache.upstream_failed"),
                    kv("result", "failure"),
                    kv("cache_business", business),
                    kv("error_code", ex.getClass().getSimpleName()));
            throw ex;
        }
        long upstreamMillis = (System.nanoTime() - start) / 1_000_000L;
        cacheMetrics.recordUpstream(business, upstreamMillis);
        boolean cacheableResult = data != null && (cacheable == null || cacheable.test(data));
        if (cacheableResult) {
            writeCache(business, cacheKey, schemaVersion, baseTtl, jitter, data);
        }
        log.info("cache miss",
                kv("module", "cache"),
                kv("event", "cache.miss"),
                kv("result", "miss"),
                kv("cache_business", business),
                kv("upstream_ms", upstreamMillis),
                kv("cacheable", cacheableResult),
                kv("lock_wait_ms", lockWaitMillis),
                kv("duration_ms", LogSupport.elapsedMillis(requestStartNanos)));
        return data;
    }

    private JsonNode readCached(String business, String cacheKey, int schemaVersion) {
        try {
            String raw = redisTemplate.opsForValue().get(cacheKey);
            if (raw == null) {
                return null;
            }
            JsonNode root = objectMapper.readTree(raw);
            if (root == null || !root.isObject()
                    || !root.path("schemaVersion").isInt()
                    || root.path("schemaVersion").asInt() != schemaVersion
                    || !root.path("cachedAt").isTextual()
                    || !root.has("data")) {
                log.warn("cache invalid entry",
                        kv("module", "cache"),
                        kv("event", "cache.invalid_entry"),
                        kv("result", "failure"),
                        kv("cache_business", business),
                        kv("error_code", "invalid_entry"));
                return null;
            }
            JsonNode data = root.get("data");
            return data == null || data.isNull() ? null : data;
        } catch (Exception ex) {
            cacheMetrics.recordRedisError(business);
            log.warn("cache read failed",
                    kv("module", "cache"),
                    kv("event", "cache.redis_error"),
                    kv("result", "failure"),
                    kv("cache_business", business),
                    kv("error_code", ex.getClass().getSimpleName()));
            return null;
        }
    }

    private void writeCache(String business,
                            String cacheKey,
                            int schemaVersion,
                            Duration baseTtl,
                            Duration jitter,
                            JsonNode data) {
        try {
            ObjectNode envelope = objectMapper.createObjectNode();
            envelope.put("schemaVersion", schemaVersion);
            envelope.put("cachedAt", Instant.now().toString());
            envelope.set("data", data);
            String payload = objectMapper.writeValueAsString(envelope);
            int bytes = payload.getBytes(StandardCharsets.UTF_8).length;
            int limit = properties.getCache().getMaxValueBytes();
            if (bytes > limit) {
                cacheMetrics.recordCacheWriteFailure(business);
                log.warn("cache write skipped",
                        kv("module", "cache"),
                        kv("event", "cache.write_skipped"),
                        kv("result", "skipped"),
                        kv("cache_business", business),
                        kv("error_code", "value_too_large"),
                        kv("bytes", bytes),
                        kv("limit", limit));
                return;
            }
            long jitterMillis = jitter == null ? 0 : Math.max(0, jitter.toMillis());
            long extra = jitterMillis == 0 ? 0
                    : ThreadLocalRandom.current().nextLong(jitterMillis + 1);
            Duration ttl = baseTtl.plusMillis(extra);
            redisTemplate.opsForValue().set(cacheKey, payload, ttl);
            cacheMetrics.recordCacheWrite(business);
        } catch (Exception ex) {
            cacheMetrics.recordCacheWriteFailure(business);
            cacheMetrics.recordRedisError(business);
            log.warn("cache write failed",
                    kv("module", "cache"),
                    kv("event", "cache.write_failed"),
                    kv("result", "failure"),
                    kv("cache_business", business),
                    kv("error_code", ex.getClass().getSimpleName()));
        }
    }

    private Boolean tryAcquireLock(String business, String lockKey, String token, Duration lockTtl) {
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, token, lockTtl);
            return acquired;
        } catch (Exception ex) {
            cacheMetrics.recordRedisError(business);
            log.warn("cache lock error",
                    kv("module", "cache"),
                    kv("event", "cache.lock_error"),
                    kv("result", "failure"),
                    kv("cache_business", business),
                    kv("error_code", ex.getClass().getSimpleName()));
            return null;
        }
    }

    private void releaseLock(String business, String lockKey, String token) {
        try {
            redisTemplate.execute(RELEASE_LOCK_SCRIPT, List.of(lockKey), token);
        } catch (Exception ex) {
            cacheMetrics.recordRedisError(business);
            log.warn("cache lock release error",
                    kv("module", "cache"),
                    kv("event", "cache.lock_release_error"),
                    kv("result", "failure"),
                    kv("cache_business", business),
                    kv("error_code", ex.getClass().getSimpleName()));
        }
    }

    public Map<String, Object> statsSnapshot() {
        return cacheMetrics.snapshot();
    }

    /**
     * 运维清理：使用 SCAN 迭代删除指定前缀，禁止在生产请求中使用 KEYS *。
     */
    public long evictByPattern(String matchPattern) {
        long startNanos = System.nanoTime();
        long deleted = 0;
        ScanOptions options = ScanOptions.scanOptions().match(matchPattern).count(500).build();
        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                if (Boolean.TRUE.equals(redisTemplate.delete(key))) {
                    deleted++;
                }
            }
        } catch (Exception ex) {
            log.error("cache evict failed",
                    kv("module", "cache"),
                    kv("event", "cache.evict_failed"),
                    kv("result", "failure"),
                    kv("error_code", ex.getClass().getSimpleName()));
            throw new IllegalStateException("清理缓存失败", ex);
        }
        log.info("cache evict completed",
                kv("module", "cache"),
                kv("event", "cache.evict"),
                kv("result", "success"),
                kv("deleted", deleted),
                kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
        return deleted;
    }
}
