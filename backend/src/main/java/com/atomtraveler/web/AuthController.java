package com.atomtraveler.web;

import com.atomtraveler.domain.UserAccount;
import com.atomtraveler.logging.RequestIdFilter;
import com.atomtraveler.logging.SecurityEventLogger;
import com.atomtraveler.mapper.UserAccountMapper;
import com.atomtraveler.security.AccountAuthorizationService;
import com.atomtraveler.security.AuthPrincipal;
import com.atomtraveler.security.AuthSessionService;
import com.atomtraveler.security.AuthUtils;
import com.atomtraveler.security.CookieService;
import com.atomtraveler.security.TokenService;
import com.atomtraveler.system.SystemSettingService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

import static net.logstash.logback.argument.StructuredArguments.kv;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);
    /** 不存在的账号做一次假校验，降低账号枚举的时序差异。 */
    private static final String DUMMY_PASSWORD_HASH =
            "$2a$10$fqkd21CxEmoMmOwtSvOt2.BOTYeg11SmVtsqOxjJBcq8JnT/PdHS.";

    private final UserAccountMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AccountAuthorizationService authorizationService;
    private final TokenService tokenService;
    private final AuthSessionService sessionService;
    private final CookieService cookieService;
    private final SystemSettingService systemSettingService;
    private final SecurityEventLogger securityEventLogger;

    public AuthController(UserAccountMapper userMapper,
                          PasswordEncoder passwordEncoder,
                          AccountAuthorizationService authorizationService,
                          TokenService tokenService,
                          AuthSessionService sessionService,
                          CookieService cookieService,
                          SystemSettingService systemSettingService,
                          SecurityEventLogger securityEventLogger) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.authorizationService = authorizationService;
        this.tokenService = tokenService;
        this.sessionService = sessionService;
        this.cookieService = cookieService;
        this.systemSettingService = systemSettingService;
        this.securityEventLogger = securityEventLogger;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody(required = false) Map<String, Object> body,
                                                     HttpServletRequest request,
                                                     HttpServletResponse response) {
        Object usernameValue = body == null ? null : body.get("username");
        Object passwordValue = body == null ? null : body.get("password");
        if (!(usernameValue instanceof String rawUsername) || !(passwordValue instanceof String password)
                || rawUsername.trim().isEmpty() || password.isEmpty()) {
            securityEventLogger.loginFailed(request, usernameValue instanceof String value ? value : "",
                    null, "invalid_request", "failure");
            return fail(HttpStatus.BAD_REQUEST, Map.of("message", "请输入账号和密码。"));
        }
        String username = rawUsername.trim();
        long startNanos = System.nanoTime();
        UserAccount user = userMapper.findByUsername(username);
        if (user == null) {
            passwordEncoder.matches(password, DUMMY_PASSWORD_HASH);
            securityEventLogger.loginFailed(request, username, null, "bad_credentials", "failure");
            return fail(HttpStatus.UNAUTHORIZED, Map.of("message", "账号或密码错误。"));
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            securityEventLogger.loginFailed(request, username, user.getId(), "bad_credentials", "failure");
            return fail(HttpStatus.UNAUTHORIZED, Map.of("message", "账号或密码错误。"));
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            MDC.put("user_id", String.valueOf(user.getId()));
            securityEventLogger.loginFailed(request, username, user.getId(), "account_disabled", "denied");
            return fail(HttpStatus.FORBIDDEN,
                    Map.of("error", "ACCOUNT_DISABLED", "message", "账号已停用，请联系管理员。"));
        }

        AccountAuthorizationService.Access access = authorizationService.resolve(user);
        boolean admin = access.roles().contains("ADMIN");
        boolean systemEnabled = systemSettingService.isEnabled();
        if (!admin && !systemEnabled) {
            MDC.put("user_id", String.valueOf(user.getId()));
            securityEventLogger.loginFailed(request, username, user.getId(), "system_closed", "denied");
            return fail(HttpStatus.FORBIDDEN,
                    Map.of("error", "system_closed", "message", "系统当前由管理员关闭，请稍后再试。"));
        }

        TokenService.IssuedToken issued;
        try {
            issued = tokenService.issue(user.getId(), user.getUsername(), user.getTokenVersion());
            sessionService.createSession(issued.sessionId(), user.getId(), issued.ttl());
        } catch (Exception ex) {
            log.error("login failed",
                    kv("module", "auth"),
                    kv("event", "login.failed"),
                    kv("result", "failure"),
                    kv("error_code", "AUTH_UNAVAILABLE"),
                    kv("user_id", user.getId()),
                    kv("duration_ms", (System.nanoTime() - startNanos) / 1_000_000L),
                    ex);
            return fail(HttpStatus.SERVICE_UNAVAILABLE,
                    Map.of("error", "AUTH_UNAVAILABLE", "message", "登录状态服务暂不可用，请稍后重试。"));
        }
        MDC.put("user_id", String.valueOf(user.getId()));
        cookieService.writeTokenCookie(request, response, issued.token(), issued.ttl());
        cookieService.rotateCsrfCookie(request, response);

        AuthPrincipal principal = authorizationService.principal(user, access, issued.sessionId());
        log.info("login succeeded",
                kv("module", "auth"),
                kv("event", "login.success"),
                kv("result", "success"),
                kv("user_id", user.getId()),
                kv("role", admin ? "admin" : "user"),
                kv("duration_ms", (System.nanoTime() - startNanos) / 1_000_000L));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("user", AuthUtils.userView(principal));
        result.put("systemEnabled", systemEnabled);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(Authentication authentication,
                                                  HttpServletRequest request,
                                                  HttpServletResponse response) {
        AuthPrincipal principal = AuthUtils.principal(authentication);
        if (principal == null) {
            return fail(HttpStatus.UNAUTHORIZED,
                    Map.of("error", "NOT_AUTHENTICATED", "message", "请先登录。"));
        }
        cookieService.ensureCsrfCookie(request, response);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("user", AuthUtils.userView(principal));
        result.put("systemEnabled", systemSettingService.isEnabled());
        return ResponseEntity.ok(result);
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletRequest request, HttpServletResponse response) {
        String token = cookieService.readToken(request);
        if (token != null && !token.isBlank()) {
            try {
                TokenService.Claims claims = tokenService.parse(token);
                try {
                    sessionService.revokeSession(claims.sessionId(), claims.userId());
                } catch (Exception ex) {
                    log.error("logout failed",
                            kv("module", "auth"),
                            kv("event", "logout.failed"),
                            kv("result", "failure"),
                            kv("error_code", "AUTH_UNAVAILABLE"),
                            kv("user_id", claims.userId()),
                            ex);
                    return fail(HttpStatus.SERVICE_UNAVAILABLE,
                            Map.of("error", "AUTH_UNAVAILABLE", "message", "退出登录暂不可用，请稍后重试。"));
                }
                log.info("logout succeeded",
                        kv("module", "auth"),
                        kv("event", "logout.success"),
                        kv("result", "success"),
                        kv("user_id", claims.userId()));
            } catch (TokenService.InvalidTokenException ignored) {
                // Token 已失效时只需清理客户端 Cookie
            }
        }
        cookieService.clearAuthCookies(request, response);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    private ResponseEntity<Map<String, Object>> fail(HttpStatus status, Map<String, Object> fields) {
        Map<String, Object> body = new LinkedHashMap<>(fields);
        body.put("request_id", RequestIdFilter.currentRequestId());
        return ResponseEntity.status(status).body(body);
    }
}
