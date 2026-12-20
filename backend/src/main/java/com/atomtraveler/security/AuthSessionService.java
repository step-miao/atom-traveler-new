package com.atomtraveler.security;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * 可撤销 Token 会话状态（Redis）：
 * - auth:session:<sid> -> userId
 * - auth:user-sessions:<userId> -> 该用户的活动会话 ID 集合
 * Key 只包含随机会话 ID，不保存 Token 原文或敏感信息。
 * Redis 异常直接向上抛出，由认证过滤器按 fail-closed 处理；业务缓存仍按 fail-open 处理。
 */
@Service
public class AuthSessionService {

    private static final String SESSION_PREFIX = "auth:session:";
    private static final String USER_SESSIONS_PREFIX = "auth:user-sessions:";

    private final StringRedisTemplate redisTemplate;

    public AuthSessionService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void createSession(String sessionId, long userId, Duration ttl) {
        redisTemplate.opsForValue().set(sessionKey(sessionId), String.valueOf(userId), ttl);
        String userSessionsKey = userSessionsKey(userId);
        redisTemplate.opsForSet().add(userSessionsKey, sessionId);
        redisTemplate.expire(userSessionsKey, ttl.plusHours(1));
    }

    public Long findUserId(String sessionId) {
        String value = redisTemplate.opsForValue().get(sessionKey(sessionId));
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public void revokeSession(String sessionId, long userId) {
        redisTemplate.delete(sessionKey(sessionId));
        redisTemplate.opsForSet().remove(userSessionsKey(userId), sessionId);
    }

    public void revokeAllForUser(long userId) {
        String userKey = userSessionsKey(userId);
        Set<String> sessionIds = redisTemplate.opsForSet().members(userKey);
        if (sessionIds != null && !sessionIds.isEmpty()) {
            List<String> keys = sessionIds.stream().map(this::sessionKey).toList();
            redisTemplate.delete(keys);
        }
        redisTemplate.delete(userKey);
    }

    private String sessionKey(String sessionId) {
        return SESSION_PREFIX + sessionId;
    }

    private String userSessionsKey(long userId) {
        return USER_SESSIONS_PREFIX + userId;
    }
}
