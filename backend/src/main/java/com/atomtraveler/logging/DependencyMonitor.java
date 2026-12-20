package com.atomtraveler.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * 系统运行日志：应用启停、数据库/Redis 连接状态。状态变化时记录，持续不可用时限频告警。
 */
@Component
public class DependencyMonitor {

    private static final Logger log = LoggerFactory.getLogger(DependencyMonitor.class);
    private static final long UNAVAILABLE_LOG_INTERVAL_MILLIS = 300_000L;

    private final DataSource dataSource;
    private final StringRedisTemplate redisTemplate;
    private final Map<String, Boolean> lastHealthy = new ConcurrentHashMap<>();
    private final Map<String, Long> lastUnavailableLogAt = new ConcurrentHashMap<>();

    public DependencyMonitor(DataSource dataSource, StringRedisTemplate redisTemplate) {
        this.dataSource = dataSource;
        this.redisTemplate = redisTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        log.info("system started",
                kv("module", "system"),
                kv("event", "system.started"),
                kv("result", "success"));
    }

    @EventListener(ContextClosedEvent.class)
    public void onApplicationStopping() {
        log.info("system stopping",
                kv("module", "system"),
                kv("event", "system.stopping"),
                kv("result", "success"));
    }

    @Scheduled(fixedDelay = 60_000L, initialDelay = 5_000L)
    public void checkDependencies() {
        check("mysql", this::mysqlHealthy);
        check("redis", this::redisHealthy);
    }

    private boolean mysqlHealthy() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2);
        }
    }

    private boolean redisHealthy() {
        try (RedisConnection connection = redisTemplate.getConnectionFactory().getConnection()) {
            return "PONG".equalsIgnoreCase(connection.ping());
        }
    }

    private void check(String dependency, DependencyCheck check) {
        long start = System.nanoTime();
        boolean healthy;
        String errorCode = null;
        try {
            healthy = check.run();
        } catch (Exception ex) {
            healthy = false;
            errorCode = ex.getClass().getSimpleName();
        }
        long durationMillis = LogSupport.elapsedMillis(start);
        Boolean previous = lastHealthy.put(dependency, healthy);
        if (healthy) {
            if (!Boolean.TRUE.equals(previous)) {
                log.info("dependency ready",
                        kv("module", "system"),
                        kv("event", "dependency.ready"),
                        kv("result", "success"),
                        kv("dependency", dependency),
                        kv("duration_ms", durationMillis));
            }
            lastUnavailableLogAt.remove(dependency);
            return;
        }
        long now = System.currentTimeMillis();
        Long lastLogAt = lastUnavailableLogAt.get(dependency);
        boolean shouldLog = !Boolean.FALSE.equals(previous)
                || lastLogAt == null
                || now - lastLogAt >= UNAVAILABLE_LOG_INTERVAL_MILLIS;
        if (shouldLog) {
            lastUnavailableLogAt.put(dependency, now);
            log.error("dependency unavailable",
                    kv("module", "system"),
                    kv("event", "dependency.unavailable"),
                    kv("result", "failure"),
                    kv("dependency", dependency),
                    kv("error_code", errorCode == null ? "unhealthy" : errorCode),
                    kv("duration_ms", durationMillis));
        }
    }

    @FunctionalInterface
    private interface DependencyCheck {
        boolean run() throws Exception;
    }
}
