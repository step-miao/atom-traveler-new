package com.atomtraveler.account;

import com.atomtraveler.domain.AdminAuditLog;
import com.atomtraveler.domain.Permission;
import com.atomtraveler.domain.Role;
import com.atomtraveler.domain.UserAccount;
import com.atomtraveler.exception.ApiException;
import com.atomtraveler.logging.RequestIdFilter;
import com.atomtraveler.mapper.AdminAuditLogMapper;
import com.atomtraveler.mapper.RoleMapper;
import com.atomtraveler.mapper.UserAccountMapper;
import com.atomtraveler.security.AccountAuthorizationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * 管理员账号管理：创建普通账号、学术模式授权、停用/启用、重置密码与审计记录。
 * 账号停用采用软停用，不提供物理删除；普通账号管理接口不能修改管理员。
 */
@Service
public class AdminAccountService {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountService.class);
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[\\p{L}\\p{N}_.-]{3,60}$");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final UserAccountMapper userMapper;
    private final RoleMapper roleMapper;
    private final AdminAuditLogMapper auditLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final AccountAuthorizationService authorizationService;
    private final ObjectMapper objectMapper;

    public AdminAccountService(UserAccountMapper userMapper,
                               RoleMapper roleMapper,
                               AdminAuditLogMapper auditLogMapper,
                               PasswordEncoder passwordEncoder,
                               AccountAuthorizationService authorizationService,
                               ObjectMapper objectMapper) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.auditLogMapper = auditLogMapper;
        this.passwordEncoder = passwordEncoder;
        this.authorizationService = authorizationService;
        this.objectMapper = objectMapper;
    }

    public List<Map<String, Object>> listUsers(String keyword, String role, String status, Boolean academicAccess) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        String roleFilter = role == null || role.isBlank() ? "" : role.trim().toUpperCase(Locale.ROOT);
        String statusFilter = status == null || status.isBlank() ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!statusFilter.isEmpty() && !"ACTIVE".equals(statusFilter) && !"DISABLED".equals(statusFilter)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_status_filter", "状态筛选只能是 ACTIVE 或 DISABLED。");
        }
        if (!roleFilter.isEmpty() && !"ADMIN".equals(roleFilter) && !"USER".equals(roleFilter)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_role_filter", "角色筛选只能是 ADMIN 或 USER。");
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (UserAccount user : userMapper.findAll()) {
            AccountAuthorizationService.Access access = authorizationService.resolve(user);
            if (!normalizedKeyword.isEmpty()
                    && !user.getUsername().toLowerCase(Locale.ROOT).contains(normalizedKeyword)) {
                continue;
            }
            if (!roleFilter.isEmpty() && access.roles().stream().noneMatch(roleCode -> roleCode.equalsIgnoreCase(roleFilter))) {
                continue;
            }
            if (!statusFilter.isEmpty() && !user.getStatus().equalsIgnoreCase(statusFilter)) {
                continue;
            }
            if (academicAccess != null && access.academicAccess() != academicAccess) {
                continue;
            }
            result.add(userView(user, access));
        }
        return result;
    }

    public Map<String, Object> getUserView(Long userId) {
        UserAccount user = requireTarget(userId);
        return userView(user, authorizationService.resolve(user));
    }

    @Transactional
    public Map<String, Object> createUser(Long actorId, String rawUsername, String password) {
        String username = rawUsername == null ? "" : rawUsername.trim();
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_username",
                    "账号名长度需为 3-60 个字符，只能包含字母、数字、下划线、点和连字符。");
        }
        validatePassword(password);
        if (userMapper.findByUsername(username) != null) {
            throw new ApiException(HttpStatus.CONFLICT, "username_exists", "账号已存在。");
        }

        UserAccount user = new UserAccount();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setStatus("ACTIVE");
        user.setAcademicAccess(false);
        user.setAcademicAccessExpiresAt(null);
        user.setTokenVersion(0);
        user.setCreatedBy(actorId);
        user.setUpdatedBy(actorId);
        userMapper.insertUser(user);
        userMapper.insertUserRole(user.getId(), "USER");

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("username", username);
        after.put("role", "USER");
        after.put("status", "ACTIVE");
        after.put("academicAccess", false);
        after.put("academicAccessExpiresAt", null);
        writeAudit(actorId, user.getId(), "CREATE_USER", null, after);
        log.info("user created",
                kv("module", "admin"),
                kv("event", "admin.user.created"),
                kv("result", "success"),
                kv("target_user_id", user.getId()));
        return getUserView(user.getId());
    }

    @Transactional
    public Map<String, Object> updateAcademicAccess(Long actorId, Long targetId,
                                                    boolean academicAccess, String expiresAtRaw) {
        UserAccount target = requireTarget(targetId);
        List<String> roles = userMapper.findRoleCodesByUserId(targetId);
        if (roles.contains("ADMIN")) {
            throw new ApiException(HttpStatus.FORBIDDEN, "target_is_admin",
                    "管理员账号的权限由角色决定，不能通过普通账号授权接口修改。");
        }
        LocalDateTime expiresAt = null;
        if (academicAccess) {
            expiresAt = parseExpiry(expiresAtRaw);
            if (expiresAt != null && !expiresAt.isAfter(LocalDateTime.now())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_expires_at", "授权到期时间必须晚于当前时间。");
            }
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("academicAccess", target.isAcademicAccess());
        before.put("academicAccessExpiresAt", formatTime(target.getAcademicAccessExpiresAt()));

        userMapper.updateAcademicAccess(targetId, academicAccess, expiresAt, actorId);

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("academicAccess", academicAccess);
        after.put("academicAccessExpiresAt", formatTime(expiresAt));
        writeAudit(actorId, targetId, "UPDATE_ACADEMIC_ACCESS", before, after);
        log.info("academic access updated",
                kv("module", "admin"),
                kv("event", "admin.academic_access.updated"),
                kv("result", "success"),
                kv("target_user_id", targetId),
                kv("academic_access", academicAccess));
        return getUserView(targetId);
    }

    @Transactional
    public Map<String, Object> updateStatus(Long actorId, Long targetId, String rawStatus) {
        String status = rawStatus == null ? "" : rawStatus.trim().toUpperCase(Locale.ROOT);
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_status", "status 只能是 ACTIVE 或 DISABLED。");
        }
        UserAccount target = requireTarget(targetId);
        List<String> roles = userMapper.findRoleCodesByUserId(targetId);
        if (roles.contains("ADMIN")) {
            if (actorId.equals(targetId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "cannot_modify_self",
                        "管理员不能停用自己或降低自己的管理权限。");
            }
            if ("DISABLED".equals(status) && "ACTIVE".equals(target.getStatus())
                    && userMapper.countActiveAdmins() <= 1) {
                throw new ApiException(HttpStatus.FORBIDDEN, "last_admin",
                        "不能停用最后一个有效管理员。");
            }
            throw new ApiException(HttpStatus.FORBIDDEN, "target_is_admin",
                    "管理员账号不能通过普通账号管理接口修改。");
        }
        if (status.equals(target.getStatus())) {
            return getUserView(targetId);
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", target.getStatus());
        before.put("tokenVersion", target.getTokenVersion());
        userMapper.updateStatus(targetId, status, actorId);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", status);
        after.put("tokenVersion", target.getTokenVersion() + 1);
        writeAudit(actorId, targetId, "UPDATE_STATUS", before, after);
        log.info("user status updated",
                kv("module", "admin"),
                kv("event", "admin.user.status.updated"),
                kv("result", "success"),
                kv("target_user_id", targetId),
                kv("status", status));
        return getUserView(targetId);
    }

    @Transactional
    public Map<String, Object> resetPassword(Long actorId, Long targetId, String newPassword) {
        validatePassword(newPassword);
        UserAccount target = requireTarget(targetId);
        List<String> roles = userMapper.findRoleCodesByUserId(targetId);
        if (roles.contains("ADMIN")) {
            throw new ApiException(HttpStatus.FORBIDDEN, "target_is_admin",
                    "管理员账号不能通过普通账号管理接口重置密码。");
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("tokenVersion", target.getTokenVersion());
        userMapper.updatePassword(targetId, passwordEncoder.encode(newPassword), actorId);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("tokenVersion", target.getTokenVersion() + 1);
        writeAudit(actorId, targetId, "RESET_PASSWORD", before, after);
        log.info("user password reset",
                kv("module", "admin"),
                kv("event", "admin.user.password_reset"),
                kv("result", "success"),
                kv("target_user_id", targetId));
        return Map.of("ok", true, "id", targetId);
    }

    public Map<String, Object> auditLogs(int page, int size, Long targetUserId, String targetUsername,
                                         Long operatorUserId, String operatorUsername,
                                         String action, String fromRaw, String toRaw) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        LocalDateTime from = parseAuditTime(fromRaw, false);
        LocalDateTime to = parseAuditTime(toRaw, true);
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_time_range", "时间范围无效。");
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("targetUserId", targetUserId);
        params.put("targetUsername", trimToNull(targetUsername));
        params.put("operatorUserId", operatorUserId);
        params.put("operatorUsername", trimToNull(operatorUsername));
        params.put("action", trimToNull(action));
        params.put("from", from);
        params.put("to", to);
        params.put("limit", safeSize);
        params.put("offset", (safePage - 1) * safeSize);
        long total = auditLogMapper.count(params);
        List<AdminAuditLog> logs = auditLogMapper.findPage(params);
        List<Map<String, Object>> items = new ArrayList<>();
        for (AdminAuditLog item : logs) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("id", item.getId());
            view.put("operatorUserId", item.getOperatorUserId());
            view.put("operatorUsername", item.getOperatorUsername());
            view.put("targetUserId", item.getTargetUserId());
            view.put("targetUsername", item.getTargetUsername());
            view.put("action", item.getAction());
            view.put("result", item.getResult());
            view.put("errorCode", item.getErrorCode());
            view.put("requestId", item.getRequestId());
            view.put("beforeValue", item.getBeforeValue());
            view.put("afterValue", item.getAfterValue());
            view.put("createdAt", formatTime(item.getCreatedAt()));
            items.add(view);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", total);
        result.put("page", safePage);
        result.put("size", safeSize);
        return result;
    }

    public List<Map<String, Object>> roles() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Role role : roleMapper.findAll()) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("id", role.getId());
            view.put("code", role.getCode());
            view.put("name", role.getName());
            view.put("description", role.getDescription());
            List<Map<String, Object>> permissions = new ArrayList<>();
            for (Permission permission : roleMapper.findPermissionsByRoleId(role.getId())) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("code", permission.getCode());
                item.put("name", permission.getName());
                item.put("category", permission.getCategory());
                item.put("description", permission.getDescription());
                permissions.add(item);
            }
            view.put("permissions", permissions);
            result.add(view);
        }
        return result;
    }

    private UserAccount requireTarget(Long targetId) {
        UserAccount user = userMapper.findById(targetId);
        if (user == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "user_not_found", "用户不存在。");
        }
        return user;
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 6 || password.length() > 64
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_password",
                    "密码长度需为 6-64 个字符，且 UTF-8 编码不超过 72 字节。");
        }
    }

    private LocalDateTime parseExpiry(String raw) {
        if (raw == null || raw.isBlank() || "null".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        String value = raw.trim();
        try {
            return LocalDateTime.parse(value);
        } catch (Exception ignored) {
            // 尝试带时区或纯日期格式
        }
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (Exception ignored) {
            // 继续
        }
        try {
            return ZonedDateTime.parse(value).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (Exception ignored) {
            // 继续
        }
        try {
            return LocalDate.parse(value).atTime(23, 59, 59);
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_expires_at",
                    "到期时间格式无效，请使用 ISO 时间或 YYYY-MM-DD。");
        }
    }

    private LocalDateTime parseAuditTime(String raw, boolean endOfDay) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        try {
            return LocalDateTime.parse(value);
        } catch (Exception ignored) {
            // 尝试带时区或纯日期格式
        }
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (Exception ignored) {
            // 继续
        }
        try {
            LocalDate date = LocalDate.parse(value);
            return endOfDay ? date.atTime(23, 59, 59) : date.atStartOfDay();
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_time_range",
                    "时间格式无效，请使用 ISO 时间或 YYYY-MM-DD。");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Map<String, Object> userView(UserAccount user, AccountAuthorizationService.Access access) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", user.getId());
        view.put("username", user.getUsername());
        view.put("role", access.roles().contains("ADMIN") ? "admin" : "user");
        view.put("roles", access.roles());
        view.put("status", user.getStatus());
        view.put("permissions", access.permissions());
        view.put("academicAccess", access.academicAccess());
        view.put("academicAccessExpiresAt", formatTime(access.academicAccessExpiresAt()));
        view.put("tourismAccess", access.permissions().contains("mode:tourism:access"));
        view.put("createdAt", formatTime(user.getCreatedAt()));
        view.put("updatedAt", formatTime(user.getUpdatedAt()));
        view.put("createdBy", user.getCreatedBy());
        view.put("updatedBy", user.getUpdatedBy());
        return view;
    }

    private void writeAudit(Long operatorId, Long targetId, String action,
                            Map<String, Object> before, Map<String, Object> after) {
        try {
            AdminAuditLog auditLog = new AdminAuditLog();
            auditLog.setOperatorUserId(operatorId);
            auditLog.setTargetUserId(targetId);
            auditLog.setAction(action);
            auditLog.setResult("SUCCESS");
            auditLog.setErrorCode(null);
            auditLog.setRequestId(RequestIdFilter.currentRequestId());
            auditLog.setBeforeValue(before == null ? null : objectMapper.writeValueAsString(before));
            auditLog.setAfterValue(after == null ? null : objectMapper.writeValueAsString(after));
            auditLogMapper.insert(auditLog);
        } catch (Exception ex) {
            // 审计记录属于管理变更的一部分，写入失败时抛出并回滚事务
            throw new IllegalStateException("审计记录写入失败", ex);
        }
    }

    private String formatTime(LocalDateTime time) {
        return time == null ? null : time.format(TIME_FORMAT);
    }
}
