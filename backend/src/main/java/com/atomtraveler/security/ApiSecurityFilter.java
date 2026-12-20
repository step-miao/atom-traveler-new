package com.atomtraveler.security;

import com.atomtraveler.domain.UserAccount;
import com.atomtraveler.logging.RequestIdFilter;
import com.atomtraveler.mapper.UserAccountMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * /api 安全过滤器：
 * 1) 对状态变更请求做 Cookie + Header 双提交 CSRF 校验（登录接口除外）；
 * 2) 校验 HttpOnly Cookie 中的 Token 签名、有效期、Redis 会话、账号状态与 token_version；
 * 3) 每次请求从数据库实时计算角色/权限/学术授权；
 * 4) Redis 会话校验异常时 fail-closed，不信任旧 Token。
 */
@Component
public class ApiSecurityFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiSecurityFilter.class);

    private final TokenService tokenService;
    private final AuthSessionService sessionService;
    private final UserAccountMapper userMapper;
    private final AccountAuthorizationService authorizationService;
    private final CookieService cookieService;
    private final ObjectMapper objectMapper;

    public ApiSecurityFilter(TokenService tokenService,
                             AuthSessionService sessionService,
                             UserAccountMapper userMapper,
                             AccountAuthorizationService authorizationService,
                             CookieService cookieService,
                             ObjectMapper objectMapper) {
        this.tokenService = tokenService;
        this.sessionService = sessionService;
        this.userMapper = userMapper;
        this.authorizationService = authorizationService;
        this.cookieService = cookieService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }
        // 登录与公开系统状态接口不要求已有 Token/CSRF
        if (path.equals("/api/auth/login") || path.equals("/api/system/status")) {
            filterChain.doFilter(request, response);
            return;
        }
        String method = request.getMethod();
        boolean safeMethod = "GET".equalsIgnoreCase(method)
                || "HEAD".equalsIgnoreCase(method)
                || "OPTIONS".equalsIgnoreCase(method);
        if (!safeMethod && !isValidCsrf(request)) {
            log.warn("csrf rejected",
                    kv("module", "security"),
                    kv("event", "csrf.rejected"),
                    kv("result", "denied"),
                    kv("error_code", "csrf_invalid"));
            writeJson(response, 403, Map.of("error", "csrf_invalid",
                    "message", "请求校验失败，请刷新页面后重试。"));
            return;
        }
        // 退出登录由控制器直接读取 Token 撤销会话，不要求当前请求建立认证上下文
        if (path.equals("/api/auth/logout")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = cookieService.readToken(request);
        if (token == null || token.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        TokenService.Claims claims;
        try {
            claims = tokenService.parse(token);
        } catch (TokenService.InvalidTokenException ex) {
            cookieService.clearTokenCookie(request, response);
            log.warn("token rejected",
                    kv("module", "auth"),
                    kv("event", "token.invalid"),
                    kv("result", "failure"),
                    kv("error_code", "invalid_token"));
            writeJson(response, 401, Map.of("error", "SESSION_INVALID",
                    "message", "登录状态已失效，请重新登录。"));
            return;
        }

        UserAccount account = userMapper.findById(claims.userId());
        if (account == null || !account.getUsername().equalsIgnoreCase(claims.username())) {
            cookieService.clearTokenCookie(request, response);
            log.warn("token rejected",
                    kv("module", "auth"),
                    kv("event", "token.invalid"),
                    kv("result", "failure"),
                    kv("error_code", "user_mismatch"),
                    kv("user_id", claims.userId()));
            writeJson(response, 401, Map.of("error", "SESSION_INVALID",
                    "message", "登录状态已失效，请重新登录。"));
            return;
        }
        MDC.put("user_id", String.valueOf(account.getId()));

        // 账号状态优先判定：即使会话/Token 已被撤销，也返回明确的停用错误码
        if (!"ACTIVE".equals(account.getStatus())) {
            try {
                sessionService.revokeAllForUser(account.getId());
            } catch (Exception ex) {
                log.warn("revoke disabled sessions failed",
                        kv("module", "auth"),
                        kv("event", "session.revoke_failed"),
                        kv("result", "failure"),
                        kv("error_code", ex.getClass().getSimpleName()),
                        kv("user_id", account.getId()));
            }
            log.warn("auth rejected",
                    kv("module", "auth"),
                    kv("event", "auth.rejected"),
                    kv("result", "denied"),
                    kv("error_code", "ACCOUNT_DISABLED"),
                    kv("user_id", account.getId()));
            cookieService.clearAuthCookies(request, response);
            writeJson(response, 401, Map.of("error", "ACCOUNT_DISABLED",
                    "message", "账号已停用，请联系管理员。"));
            return;
        }

        Long sessionUserId;
        try {
            sessionUserId = sessionService.findUserId(claims.sessionId());
        } catch (Exception ex) {
            // 认证会话校验必须 fail-closed
            log.error("auth session check failed",
                    kv("module", "auth"),
                    kv("event", "auth.unavailable"),
                    kv("result", "failure"),
                    kv("error_code", "AUTH_UNAVAILABLE"),
                    kv("user_id", account.getId()),
                    ex);
            writeJson(response, 503, Map.of("error", "AUTH_UNAVAILABLE",
                    "message", "登录状态校验暂不可用，请稍后重试。"));
            return;
        }
        if (sessionUserId == null || !sessionUserId.equals(claims.userId())) {
            cookieService.clearTokenCookie(request, response);
            log.warn("session rejected",
                    kv("module", "auth"),
                    kv("event", "session.invalid"),
                    kv("result", "failure"),
                    kv("error_code", "session_revoked"),
                    kv("user_id", account.getId()));
            writeJson(response, 401, Map.of("error", "SESSION_INVALID",
                    "message", "登录状态已失效，请重新登录。"));
            return;
        }
        if (account.getTokenVersion() != claims.tokenVersion()) {
            cookieService.clearTokenCookie(request, response);
            log.warn("session rejected",
                    kv("module", "auth"),
                    kv("event", "session.invalid"),
                    kv("result", "failure"),
                    kv("error_code", "token_version_mismatch"),
                    kv("user_id", account.getId()));
            writeJson(response, 401, Map.of("error", "SESSION_INVALID",
                    "message", "登录状态已失效，请重新登录。"));
            return;
        }

        AccountAuthorizationService.Access access = authorizationService.resolve(account);
        AuthPrincipal principal = authorizationService.principal(account, access, claims.sessionId());
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal, null, authorizationService.authorities(access));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        filterChain.doFilter(request, response);
    }

    private boolean isValidCsrf(HttpServletRequest request) {
        String cookieValue = cookieService.readCookie(request, CookieService.CSRF_COOKIE);
        String headerValue = request.getHeader(CookieService.CSRF_HEADER);
        if (cookieValue == null || cookieValue.isBlank() || headerValue == null || headerValue.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(cookieValue.getBytes(StandardCharsets.UTF_8),
                headerValue.getBytes(StandardCharsets.UTF_8));
    }

    private void writeJson(HttpServletResponse response, int status, Map<String, Object> body) throws IOException {
        Map<String, Object> payload = new LinkedHashMap<>(body);
        payload.put("request_id", RequestIdFilter.currentRequestId());
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), payload);
    }
}
