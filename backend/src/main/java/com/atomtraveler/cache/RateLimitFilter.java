package com.atomtraveler.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * 业务接口限流：按接口 + 客户端标识（IP）在内存中做 60 秒滑动窗口限流，
 * 避免高频无效请求反复打到上游；不把用户输入写入 Redis。
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final int LIMIT_PER_WINDOW = 60;
    private static final long WINDOW_MILLIS = 60_000L;
    private static final Set<String> LIMITED_PATHS = Set.of(
            "/api/route-plan",
            "/api/spot-analysis",
            "/api/travel-ai",
            "/api/trajectory-analysis",
            "/api/path-completion",
            "/api/place-search",
            "/api/travel-leg"
    );

    private final ConcurrentHashMap<String, Deque<Long>> windows = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    public RateLimitFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!"POST".equalsIgnoreCase(request.getMethod()) || !LIMITED_PATHS.contains(path)) {
            filterChain.doFilter(request, response);
            return;
        }
        String clientId = resolveClientId(request);
        String key = path + "|" + clientId;
        if (!allow(key)) {
            log.warn("rate limit rejected",
                    kv("module", "security"),
                    kv("event", "rate_limit.rejected"),
                    kv("result", "denied"),
                    kv("error_code", "rate_limited"),
                    kv("endpoint", path));
            response.setStatus(429);
            response.setContentType("application/json");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            objectMapper.writeValue(response.getWriter(),
                    Map.of("error", "rate_limited", "message", "请求过于频繁，请稍后重试。"));
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean allow(String key) {
        long now = System.currentTimeMillis();
        Deque<Long> window = windows.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() >= WINDOW_MILLIS) {
                window.pollFirst();
            }
            if (window.size() >= LIMIT_PER_WINDOW) {
                return false;
            }
            window.addLast(now);
            return true;
        }
    }

    private String resolveClientId(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma >= 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr();
    }
}
