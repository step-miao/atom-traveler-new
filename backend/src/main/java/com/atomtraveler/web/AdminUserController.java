package com.atomtraveler.web;

import com.atomtraveler.account.AdminAccountService;
import com.atomtraveler.exception.ApiException;
import com.atomtraveler.security.AuthPrincipal;
import com.atomtraveler.security.AuthSessionService;
import com.atomtraveler.security.AuthUtils;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * 管理员账号管理接口（按《RBAC权限与账号管理开发要求》）。
 */
@RestController
@RequestMapping("/api/admin")
public class AdminUserController {

    private static final Logger log = LoggerFactory.getLogger(AdminUserController.class);

    private final AdminAccountService accountService;
    private final AuthSessionService sessionService;

    public AdminUserController(AdminAccountService accountService, AuthSessionService sessionService) {
        this.accountService = accountService;
        this.sessionService = sessionService;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('user:list')")
    public List<Map<String, Object>> users(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String role,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String academicAccess,
                                           Authentication authentication) {
        if (keyword != null && !keyword.isBlank()
                && !AuthUtils.permissions(authentication).contains("user:search")) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden", "缺少按账号搜索权限。");
        }
        Boolean academicFilter = null;
        if (academicAccess != null && !academicAccess.isBlank()) {
            if ("true".equalsIgnoreCase(academicAccess)) {
                academicFilter = true;
            } else if ("false".equalsIgnoreCase(academicAccess)) {
                academicFilter = false;
            } else {
                throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_academic_filter",
                        "academicAccess 筛选只能是 true 或 false。");
            }
        }
        return accountService.listUsers(keyword, role, status, academicFilter);
    }

    @PostMapping("/users")
    @PreAuthorize("hasAuthority('user:create')")
    public Map<String, Object> createUser(@RequestBody(required = false) JsonNode body,
                                          Authentication authentication) {
        if (body == null || !body.isObject()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request", "请求体不能为空。");
        }
        if (body.hasNonNull("role") && !"USER".equalsIgnoreCase(body.get("role").asText())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_role", "只能创建普通账号。");
        }
        String username = body.path("username").isTextual() ? body.get("username").asText() : null;
        String password = body.path("password").isTextual() ? body.get("password").asText() : null;
        return accountService.createUser(actorId(authentication), username, password);
    }

    @PatchMapping("/users/{id}/academic-access")
    @PreAuthorize("hasAuthority('user:academic-access:update')")
    public Map<String, Object> updateAcademicAccess(@PathVariable Long id,
                                                    @RequestBody(required = false) JsonNode body,
                                                    Authentication authentication) {
        if (body == null || !body.isObject() || !body.path("academicAccess").isBoolean()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request", "academicAccess 必须是布尔值。");
        }
        String expiresAt = null;
        if (body.has("expiresAt") && !body.get("expiresAt").isNull()) {
            if (!body.get("expiresAt").isTextual()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_expires_at", "到期时间格式无效。");
            }
            expiresAt = body.get("expiresAt").asText();
        }
        return accountService.updateAcademicAccess(actorId(authentication), id,
                body.get("academicAccess").asBoolean(), expiresAt);
    }

    @PatchMapping("/users/{id}/status")
    @PreAuthorize("hasAuthority('user:status:update')")
    public Map<String, Object> updateStatus(@PathVariable Long id,
                                            @RequestBody(required = false) JsonNode body,
                                            Authentication authentication) {
        if (body == null || !body.isObject() || !body.path("status").isTextual()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_status", "status 必须是 ACTIVE 或 DISABLED。");
        }
        Map<String, Object> result = accountService.updateStatus(actorId(authentication), id, body.get("status").asText());
        revokeSessionsBestEffort(id);
        return result;
    }

    @PostMapping("/users/{id}/reset-password")
    @PreAuthorize("hasAuthority('user:password:reset')")
    public Map<String, Object> resetPassword(@PathVariable Long id,
                                             @RequestBody(required = false) JsonNode body,
                                             Authentication authentication) {
        if (body == null || !body.isObject() || !body.path("newPassword").isTextual()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_password", "newPassword 必须是字符串。");
        }
        Map<String, Object> result = accountService.resetPassword(actorId(authentication), id,
                body.get("newPassword").asText());
        revokeSessionsBestEffort(id);
        return result;
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('audit:read')")
    public Map<String, Object> auditLogs(@RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestParam(required = false) Long targetUserId,
                                         @RequestParam(required = false) String targetUsername,
                                         @RequestParam(required = false) Long operatorUserId,
                                         @RequestParam(required = false) String operatorUsername,
                                         @RequestParam(required = false) String action,
                                         @RequestParam(required = false) String from,
                                         @RequestParam(required = false) String to) {
        return accountService.auditLogs(page, size, targetUserId, targetUsername,
                operatorUserId, operatorUsername, action, from, to);
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAnyAuthority('user:list', 'user:create')")
    public List<Map<String, Object>> roles() {
        return accountService.roles();
    }

    private Long actorId(Authentication authentication) {
        AuthPrincipal principal = AuthUtils.principal(authentication);
        if (principal == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "unauthorized", "请先登录。");
        }
        return principal.userId();
    }

    private void revokeSessionsBestEffort(Long userId) {
        try {
            // 数据库事务提交完成后再撤销 Redis 会话
            sessionService.revokeAllForUser(userId);
        } catch (Exception ex) {
            // token_version 已在数据库递增，即使 Redis 暂时不可用旧 Token 也会失效
            log.warn("revoke user sessions failed",
                    kv("module", "auth"),
                    kv("event", "session.revoke_failed"),
                    kv("result", "failure"),
                    kv("error_code", ex.getClass().getSimpleName()),
                    kv("target_user_id", userId));
        }
    }
}
