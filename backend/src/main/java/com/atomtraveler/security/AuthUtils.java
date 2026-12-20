package com.atomtraveler.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AuthUtils {

    private AuthUtils() {
    }

    public static boolean isAdmin(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
    }

    public static List<String> permissions(Authentication authentication) {
        if (authentication == null) {
            return List.of();
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> !authority.startsWith("ROLE_"))
                .sorted()
                .toList();
    }

    public static AuthPrincipal principal(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        return authentication.getPrincipal() instanceof AuthPrincipal principal ? principal : null;
    }

    public static Map<String, Object> userView(Authentication authentication) {
        AuthPrincipal principal = principal(authentication);
        if (principal != null) {
            return userView(principal);
        }
        Map<String, Object> user = new LinkedHashMap<>();
        if (authentication != null) {
            user.put("username", authentication.getName());
            user.put("role", isAdmin(authentication) ? "admin" : "user");
            user.put("permissions", permissions(authentication));
        }
        return user;
    }

    public static Map<String, Object> userView(AuthPrincipal principal) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", principal.userId());
        user.put("username", principal.username());
        user.put("role", principal.isAdmin() ? "admin" : "user");
        user.put("roles", principal.roles());
        user.put("permissions", principal.permissions());
        user.put("status", principal.status());
        user.put("academicAccess", principal.academicAccess());
        user.put("academicAccessExpiresAt", principal.academicAccessExpiresAt() == null
                ? null : principal.academicAccessExpiresAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        user.put("tourismAccess", principal.permissions().contains("mode:tourism:access"));
        return user;
    }
}
