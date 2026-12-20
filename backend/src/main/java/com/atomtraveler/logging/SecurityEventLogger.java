package com.atomtraveler.logging;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * 认证安全日志：对相同来源/账号的登录失败做 30 秒窗口聚合，避免日志刷屏，
 * 同时通过调度刷新保证被抑制的次数不会丢失。
 */
@Component
public class SecurityEventLogger {

    private static final Logger log = LoggerFactory.getLogger(SecurityEventLogger.class);
    private static final long WINDOW_MILLIS = 30_000L;
    private static final long STATE_TTL_MILLIS = 300_000L;

    private final ConcurrentHashMap<String, FailureCounter> counters = new ConcurrentHashMap<>();

    public void loginFailed(HttpServletRequest request, String username, Long userId,
                            String errorCode, String result) {
        String key = clientKey(request) + "|" + maskAccount(username) + "|" + errorCode + "|" + result;
        long now = System.currentTimeMillis();
        FailureCounter counter = counters.computeIfAbsent(key,
                ignored -> new FailureCounter(now - WINDOW_MILLIS, userId, errorCode, result));
        int count = 0;
        synchronized (counter) {
            counter.userId = userId;
            counter.errorCode = errorCode;
            counter.result = result;
            counter.pending++;
            if (now - counter.lastLogAt >= WINDOW_MILLIS) {
                count = counter.pending;
                counter.pending = 0;
                counter.lastLogAt = now;
            }
        }
        if (count > 0) {
            logAggregated(userId, errorCode, result, count);
        }
    }

    @Scheduled(fixedDelay = 30_000L)
    public void flushAggregated() {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, FailureCounter> entry : counters.entrySet()) {
            FailureCounter counter = entry.getValue();
            int count = 0;
            Long userId;
            String errorCode;
            String result;
            synchronized (counter) {
                if (counter.pending > 0 && now - counter.lastLogAt >= WINDOW_MILLIS) {
                    count = counter.pending;
                    counter.pending = 0;
                    counter.lastLogAt = now;
                }
                if (counter.pending == 0 && now - counter.lastLogAt >= STATE_TTL_MILLIS) {
                    counters.remove(entry.getKey(), counter);
                    continue;
                }
                userId = counter.userId;
                errorCode = counter.errorCode;
                result = counter.result;
            }
            if (count > 0) {
                logAggregated(userId, errorCode, result, count);
            }
        }
    }

    private void logAggregated(Long userId, String errorCode, String result, int count) {
        if (userId != null) {
            log.warn("login failed",
                    kv("module", "auth"),
                    kv("event", "login.failed"),
                    kv("result", result),
                    kv("error_code", errorCode),
                    kv("user_id", userId),
                    kv("count", count),
                    kv("window_ms", WINDOW_MILLIS));
        } else {
            log.warn("login failed",
                    kv("module", "auth"),
                    kv("event", "login.failed"),
                    kv("result", result),
                    kv("error_code", errorCode),
                    kv("count", count),
                    kv("window_ms", WINDOW_MILLIS));
        }
    }

    private String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma >= 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr();
    }

    private String maskAccount(String username) {
        if (username == null || username.isBlank()) {
            return "unknown";
        }
        String trimmed = username.trim();
        return trimmed.charAt(0) + "***";
    }

    private static final class FailureCounter {
        private long lastLogAt;
        private int pending;
        private Long userId;
        private String errorCode;
        private String result;

        private FailureCounter(long lastLogAt, Long userId, String errorCode, String result) {
            this.lastLogAt = lastLogAt;
            this.userId = userId;
            this.errorCode = errorCode;
            this.result = result;
        }
    }
}
