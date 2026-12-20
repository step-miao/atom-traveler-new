package com.atomtraveler.security;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 当前请求的认证主体：由 Token 对应的数据库账号实时计算角色、权限与学术授权。
 */
public record AuthPrincipal(
        Long userId,
        String username,
        String status,
        boolean academicAccess,
        LocalDateTime academicAccessExpiresAt,
        int tokenVersion,
        String sessionId,
        List<String> roles,
        List<String> permissions
) implements Principal {

    @Override
    public String getName() {
        return username;
    }

    public boolean isAdmin() {
        return roles != null && roles.contains("ADMIN");
    }
}
