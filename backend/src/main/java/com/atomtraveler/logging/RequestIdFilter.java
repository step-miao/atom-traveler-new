package com.atomtraveler.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 为每个 HTTP 请求建立 request_id，写入 MDC 与响应头 X-Request-ID，并在请求结束后清理 MDC。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-ID";
    public static final String MDC_KEY = "request_id";
    public static final String START_TIME_ATTRIBUTE = "atom.request.startNanos";
    private static final Pattern VALID_REQUEST_ID = Pattern.compile("^[A-Za-z0-9._-]{1,128}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String requestId = request.getHeader(HEADER);
        if (requestId == null || !VALID_REQUEST_ID.matcher(requestId).matches()) {
            requestId = UUID.randomUUID().toString();
        }
        MDC.put(MDC_KEY, requestId);
        MDC.remove("user_id");
        request.setAttribute(START_TIME_ATTRIBUTE, System.nanoTime());
        response.setHeader(HEADER, requestId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.clear();
        }
    }

    public static String currentRequestId() {
        return MDC.get(MDC_KEY);
    }

    public static long elapsedMillis(HttpServletRequest request) {
        Object value = request.getAttribute(START_TIME_ATTRIBUTE);
        if (value instanceof Long startNanos) {
            return Math.max(0, (System.nanoTime() - startNanos) / 1_000_000L);
        }
        return 0L;
    }
}
