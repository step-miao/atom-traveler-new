package com.atomtraveler.web;

import com.atomtraveler.domain.SysPermission;
import com.atomtraveler.domain.SysRole;
import com.atomtraveler.domain.SysUser;
import com.atomtraveler.exception.ApiException;
import com.atomtraveler.mapper.SysRoleMapper;
import com.atomtraveler.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RBAC 管理接口：只有拥有 user:manage 权限的角色（管理员）可以访问。
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAuthority('user:manage')")
public class AdminUserController {

    private static final Logger log = LoggerFactory.getLogger(AdminUserController.class);

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;

    public AdminUserController(SysUserMapper userMapper, SysRoleMapper roleMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/users")
    public List<Map<String, Object>> users() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (SysUser user : userMapper.findAll()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", user.getId());
            item.put("username", user.getUsername());
            item.put("nickname", user.getNickname());
            item.put("enabled", user.isEnabled());
            item.put("roles", userMapper.findRoleCodesByUserId(user.getId()));
            item.put("permissions", userMapper.findPermissionCodesByUserId(user.getId()));
            item.put("createdAt", user.getCreatedAt());
            result.add(item);
        }
        return result;
    }

    @PostMapping("/users")
    @Transactional
    public Map<String, Object> createUser(@RequestBody(required = false) Map<String, Object> body) {
        String username = body != null && body.get("username") instanceof String value ? value.trim() : "";
        String password = body != null && body.get("password") instanceof String value ? value : "";
        String nickname = body != null && body.get("nickname") instanceof String value ? value.trim() : "";
        String roleCode = body != null && body.get("role") instanceof String value
                ? value.trim().toUpperCase() : "USER";
        if (username.length() < 3 || username.length() > 60) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_username", "账号长度需为 3-60 个字符。");
        }
        if (password.length() < 6) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_password", "密码长度至少 6 位。");
        }
        SysRole role = roleMapper.findByCode(roleCode);
        if (role == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_role", "角色不存在。");
        }
        if (userMapper.findByUsername(username) != null) {
            throw new ApiException(HttpStatus.CONFLICT, "username_exists", "账号已存在。");
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setNickname(nickname.isEmpty() ? null : nickname);
        user.setEnabled(true);
        userMapper.insertUser(user);
        userMapper.insertUserRole(user.getId(), roleCode);
        log.info("管理员创建用户：username={}, role={}", username, roleCode);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", user.getId());
        result.put("username", username);
        result.put("nickname", user.getNickname());
        result.put("role", roleCode);
        return result;
    }

    @PutMapping("/users/{id}/enabled")
    @Transactional
    public Map<String, Object> updateEnabled(@PathVariable Long id,
                                             @RequestBody(required = false) Map<String, Object> body) {
        if (body == null || !(body.get("enabled") instanceof Boolean enabled)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_enabled", "enabled 必须是布尔值。");
        }
        if (userMapper.findById(id) == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "user_not_found", "用户不存在。");
        }
        userMapper.updateEnabled(id, enabled);
        return Map.of("id", id, "enabled", enabled);
    }

    @DeleteMapping("/users/{id}")
    @Transactional
    public Map<String, Object> deleteUser(@PathVariable Long id, Authentication authentication) {
        SysUser user = userMapper.findById(id);
        if (user == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "user_not_found", "用户不存在。");
        }
        if (authentication != null && authentication.getName().equals(user.getUsername())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "cannot_delete_self", "不能删除当前登录账号。");
        }
        userMapper.deleteUserRoles(id);
        userMapper.deleteUser(id);
        log.info("管理员删除用户：id={}, username={}", id, user.getUsername());
        return Map.of("ok", true);
    }

    @GetMapping("/roles")
    public List<Map<String, Object>> roles() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (SysRole role : roleMapper.findAll()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", role.getId());
            item.put("code", role.getCode());
            item.put("name", role.getName());
            List<Map<String, Object>> permissions = new ArrayList<>();
            for (SysPermission permission : roleMapper.findPermissionsByRoleId(role.getId())) {
                permissions.add(Map.of("code", permission.getCode(), "name", permission.getName()));
            }
            item.put("permissions", permissions);
            result.add(item);
        }
        return result;
    }
}
