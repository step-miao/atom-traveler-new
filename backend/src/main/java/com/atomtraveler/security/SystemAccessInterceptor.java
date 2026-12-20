package com.atomtraveler.security;

import com.atomtraveler.system.SystemSettingService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * 系统关闭时，已登录的普通用户不能调用业务 API；管理员不受影响。
 */
@Component
public class SystemAccessInterceptor implements HandlerInterceptor {

    private final SystemSettingService systemSettingService;

    public SystemAccessInterceptor(SystemSettingService systemSettingService) {
        this.systemSettingService = systemSettingService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/")
                || path.startsWith("/api/auth/")
                || path.equals("/api/system/status")) {
            return true;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || AuthUtils.isAdmin(authentication)) {
            return true;
        }
        if (systemSettingService.isEnabled()) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"error\":\"system_closed\",\"message\":\"系统当前由管理员关闭，请稍后再试。\"}");
        return false;
    }
}
