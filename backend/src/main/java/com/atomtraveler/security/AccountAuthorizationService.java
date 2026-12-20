package com.atomtraveler.security;

import com.atomtraveler.domain.UserAccount;
import com.atomtraveler.mapper.UserAccountMapper;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 根据数据库中的账号角色、角色权限以及账号学术授权权益，实时计算有效权限。
 * 每次请求都从数据库读取，因此管理员修改授权后下一次请求立即生效。
 */
@Service
public class AccountAuthorizationService {

    private final UserAccountMapper userMapper;

    public AccountAuthorizationService(UserAccountMapper userMapper) {
        this.userMapper = userMapper;
    }

    public record Access(List<String> roles, List<String> permissions,
                         boolean academicAccess, LocalDateTime academicAccessExpiresAt) {
    }

    public Access resolve(UserAccount user) {
        List<String> roles = List.copyOf(userMapper.findRoleCodesByUserId(user.getId()));
        boolean admin = roles.contains("ADMIN");
        LinkedHashSet<String> permissions = new LinkedHashSet<>(
                userMapper.findPermissionCodesByUserId(user.getId()));
        LocalDateTime expiresAt = user.getAcademicAccessExpiresAt();
        boolean academicAccess;
        if (admin) {
            academicAccess = true;
            permissions.add("mode:tourism:access");
            permissions.add("mode:academic:access");
            expiresAt = null;
        } else {
            academicAccess = user.isAcademicAccess()
                    && (expiresAt == null || expiresAt.isAfter(LocalDateTime.now()));
            if (academicAccess) {
                permissions.add("mode:academic:access");
            } else {
                permissions.remove("mode:academic:access");
            }
        }
        List<String> sortedPermissions = permissions.stream().sorted().toList();
        return new Access(roles, sortedPermissions, academicAccess, expiresAt);
    }

    public AuthPrincipal principal(UserAccount user, Access access, String sessionId) {
        return new AuthPrincipal(
                user.getId(),
                user.getUsername(),
                user.getStatus(),
                access.academicAccess(),
                access.academicAccessExpiresAt(),
                user.getTokenVersion(),
                sessionId,
                access.roles(),
                access.permissions()
        );
    }

    public List<GrantedAuthority> authorities(Access access) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        for (String role : access.roles()) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()));
        }
        for (String permission : access.permissions()) {
            authorities.add(new SimpleGrantedAuthority(permission));
        }
        return authorities;
    }
}
