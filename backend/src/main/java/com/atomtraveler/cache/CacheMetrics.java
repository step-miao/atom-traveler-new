package com.atomtraveler.cache;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 按业务类型统计缓存命中率、回源次数、耗时与错误数，供日志与运维接口观察。
 */
@Component
public class CacheMetrics {

    private static final List<String> BUSINESSES = List.of("amap-route", "amap-regeo", "spot-analysis");

    private final ConcurrentHashMap<String, BusinessStats> stats = new ConcurrentHashMap<>();

    public CacheMetrics() {
        for (String business : BUSINESSES) {
            stats.put(business, new BusinessStats());
        }
    }

    private BusinessStats stats(String business) {
        return stats.computeIfAbsent(business, key -> new BusinessStats());
    }

    public void recordHit(String business) {
        stats(business).hits.incrementAndGet();
    }

    public void recordMiss(String business) {
        stats(business).misses.incrementAndGet();
    }

    public void recordUpstream(String business, long millis) {
        BusinessStats item = stats(business);
        item.upstreamLoads.incrementAndGet();
        item.totalUpstreamMillis.addAndGet(Math.max(0, millis));
    }

    public void recordUpstreamError(String business) {
        stats(business).upstreamErrors.incrementAndGet();
    }

    public void recordLockAcquire(String business) {
        stats(business).lockAcquisitions.incrementAndGet();
    }

    public void recordLockWait(String business, long millis) {
        stats(business).totalLockWaitMillis.addAndGet(Math.max(0, millis));
    }

    public void recordLockWaitTimeout(String business, long millis) {
        BusinessStats item = stats(business);
        item.lockWaitTimeouts.incrementAndGet();
        item.totalLockWaitMillis.addAndGet(Math.max(0, millis));
    }

    public void recordCacheWrite(String business) {
        stats(business).cacheWrites.incrementAndGet();
    }

    public void recordCacheWriteFailure(String business) {
        stats(business).cacheWriteFailures.incrementAndGet();
    }

    public void recordRedisError(String business) {
        stats(business).redisErrors.incrementAndGet();
    }

    public Map<String, Object> snapshot() {
        Map<String, Object> result = new LinkedHashMap<>();
        stats.forEach((business, item) -> {
            long hits = item.hits.get();
            long misses = item.misses.get();
            long lookups = hits + misses;
            long upstreamLoads = item.upstreamLoads.get();
            long upstreamMillis = item.totalUpstreamMillis.get();
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("hits", hits);
            view.put("misses", misses);
            view.put("hitRate", lookups == 0 ? 0.0 : (double) hits / lookups);
            view.put("upstreamLoads", upstreamLoads);
            view.put("upstreamErrors", item.upstreamErrors.get());
            view.put("averageUpstreamMillis", upstreamLoads == 0 ? 0.0 : (double) upstreamMillis / upstreamLoads);
            view.put("lockAcquisitions", item.lockAcquisitions.get());
            view.put("lockWaitTimeouts", item.lockWaitTimeouts.get());
            view.put("totalLockWaitMillis", item.totalLockWaitMillis.get());
            view.put("cacheWrites", item.cacheWrites.get());
            view.put("cacheWriteFailures", item.cacheWriteFailures.get());
            view.put("redisErrors", item.redisErrors.get());
            result.put(business, view);
        });
        return result;
    }

    private static final class BusinessStats {
        private final AtomicLong hits = new AtomicLong();
        private final AtomicLong misses = new AtomicLong();
        private final AtomicLong upstreamLoads = new AtomicLong();
        private final AtomicLong upstreamErrors = new AtomicLong();
        private final AtomicLong totalUpstreamMillis = new AtomicLong();
        private final AtomicLong lockAcquisitions = new AtomicLong();
        private final AtomicLong lockWaitTimeouts = new AtomicLong();
        private final AtomicLong totalLockWaitMillis = new AtomicLong();
        private final AtomicLong cacheWrites = new AtomicLong();
        private final AtomicLong cacheWriteFailures = new AtomicLong();
        private final AtomicLong redisErrors = new AtomicLong();
    }
}
