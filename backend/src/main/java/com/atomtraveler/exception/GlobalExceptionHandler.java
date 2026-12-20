package com.atomtraveler.exception;

import com.atomtraveler.account.AdminAuditFailureRecorder;
import com.atomtraveler.logging.LogSupport;
import com.atomtraveler.logging.RequestIdFilter;
import com.atomtraveler.security.AuthPrincipal;
import com.atomtraveler.security.AuthUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static net.logstash.logback.argument.StructuredArguments.kv;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final Pattern ADMIN_USER_ACTION = Pattern.compile(
            "^/api/admin/users/(\\d+)/(academic-access|status|reset-password)$");

    private final AdminAuditFailureRecorder auditFailureRecorder;

    public GlobalExceptionHandler(AdminAuditFailureRecorder auditFailureRecorder) {
        this.auditFailureRecorder = auditFailureRecorder;
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> handleApiException(ApiException ex, HttpServletRequest request) {
        String module = LogSupport.moduleForPath(request.getRequestURI());
        String errorCode = LogSupport.errorCode(ex);
        HttpStatus status = ex.getStatus();
        long durationMillis = RequestIdFilter.elapsedMillis(request);
        if (status.is5xxServerError()) {
            log.error("request failed",
                    kv("module", module),
                    kv("event", module + ".failed"),
                    kv("result", "failure"),
                    kv("error_code", errorCode),
                    kv("status_code", status.value()),
                    kv("duration_ms", durationMillis));
        } else {
            log.warn("request failed",
                    kv("module", module),
                    kv("event", module + ".failed"),
                    kv("result", "failure"),
                    kv("error_code", errorCode),
                    kv("status_code", status.value()),
                    kv("duration_ms", durationMillis));
        }
        recordAdminFailureIfApplicable(request, errorCode);
        Map<String, Object> body = new LinkedHashMap<>();
        if (ex.getError() != null) {
            body.put("error", ex.getError());
        }
        if (ex.getMessage() != null) {
            body.put("message", ex.getMessage());
        }
        return error(status, body);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("access denied",
                kv("module", "security"),
                kv("event", "access.denied"),
                kv("result", "denied"),
                kv("error_code", "forbidden"),
                kv("status_code", HttpStatus.FORBIDDEN.value()),
                kv("duration_ms", RequestIdFilter.elapsedMillis(request)));
        recordAdminFailureIfApplicable(request, "access_denied");
        return error(HttpStatus.FORBIDDEN, Map.of("error", "forbidden", "message", "没有权限访问该资源。"));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    public ResponseEntity<Map<String, Object>> handleBadRequest(Exception ex, HttpServletRequest request) {
        log.warn("invalid request",
                kv("module", "request"),
                kv("event", "request.failed"),
                kv("result", "failure"),
                kv("error_code", "invalid_request"),
                kv("status_code", HttpStatus.BAD_REQUEST.value()),
                kv("duration_ms", RequestIdFilter.elapsedMillis(request)));
        recordAdminFailureIfApplicable(request, "invalid_request");
        return error(HttpStatus.BAD_REQUEST, Map.of("message", "请求参数格式错误。"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleOther(Exception ex, HttpServletRequest request) {
        log.error("unhandled server error",
                kv("module", LogSupport.moduleForPath(request.getRequestURI())),
                kv("event", "request.failed"),
                kv("result", "failure"),
                kv("error_code", "unhandled_exception"),
                kv("status_code", HttpStatus.INTERNAL_SERVER_ERROR.value()),
                kv("duration_ms", RequestIdFilter.elapsedMillis(request)),
                ex);
        recordAdminFailureIfApplicable(request, "unhandled_exception");
        return error(HttpStatus.INTERNAL_SERVER_ERROR,
                Map.of("error", "internal_error", "message", "服务器内部错误，请稍后重试。"));
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, Map<String, Object> fields) {
        Map<String, Object> body = new LinkedHashMap<>(fields);
        String requestId = RequestIdFilter.currentRequestId();
        if (requestId != null) {
            body.put("request_id", requestId);
        }
        return ResponseEntity.status(status).body(body);
    }

    /**
     * 管理类变更失败时，把失败结果写入独立事务审计表。
     */
    private void recordAdminFailureIfApplicable(HttpServletRequest request, String errorCode) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        String action = null;
        Long targetId = null;
        Matcher matcher = ADMIN_USER_ACTION.matcher(path);
        if (matcher.matches()) {
            targetId = Long.parseLong(matcher.group(1));
            action = switch (matcher.group(2)) {
                case "academic-access" -> "UPDATE_ACADEMIC_ACCESS";
                case "status" -> "UPDATE_STATUS";
                case "reset-password" -> "RESET_PASSWORD";
                default -> null;
            };
        } else if (path.equals("/api/admin/users") && "POST".equalsIgnoreCase(method)) {
            action = "CREATE_USER";
        }
        if (action == null) {
            return;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        AuthPrincipal principal = AuthUtils.principal(authentication);
        if (principal == null) {
            return;
        }
        auditFailureRecorder.recordFailure(principal.userId(), targetId, action, errorCode);
    }
}
