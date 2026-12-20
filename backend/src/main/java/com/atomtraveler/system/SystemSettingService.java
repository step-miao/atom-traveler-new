package com.atomtraveler.system;

import com.atomtraveler.config.AppProperties;
import com.atomtraveler.mapper.SysConfigMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * 系统开放状态：持久化在 sys_config，运行时以 Redis 作为缓存。
 */
@Service
public class SystemSettingService {

    private static final Logger log = LoggerFactory.getLogger(SystemSettingService.class);
    private static final String CONFIG_KEY = "system.start_open";
    private static final String REDIS_KEY = "atom:system:enabled";

    private final SysConfigMapper configMapper;
    private final StringRedisTemplate redisTemplate;
    private final AppProperties properties;

    public SystemSettingService(SysConfigMapper configMapper,
                                StringRedisTemplate redisTemplate,
                                AppProperties properties) {
        this.configMapper = configMapper;
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    public boolean isEnabled() {
        try {
            String cached = redisTemplate.opsForValue().get(REDIS_KEY);
            if (cached != null) {
                return "true".equalsIgnoreCase(cached);
            }
        } catch (Exception ex) {
            log.warn("system status cache read failed",
                    kv("module", "system"),
                    kv("event", "system.cache_error"),
                    kv("result", "failure"),
                    kv("error_code", ex.getClass().getSimpleName()));
        }

        String stored = configMapper.findValue(CONFIG_KEY);
        boolean enabled = stored == null
                ? properties.isSystemDefaultOpen()
                : "true".equalsIgnoreCase(stored);
        cache(enabled);
        return enabled;
    }

    @Transactional
    public boolean update(boolean enabled) {
        String value = Boolean.toString(enabled);
        if (configMapper.update(CONFIG_KEY, value) == 0) {
            configMapper.insert(CONFIG_KEY, value);
        }
        cache(enabled);
        log.info("system status updated",
                kv("module", "admin"),
                kv("event", "system.status.updated"),
                kv("result", "success"),
                kv("enabled", enabled));
        return enabled;
    }

    private void cache(boolean enabled) {
        try {
            redisTemplate.opsForValue().set(REDIS_KEY, Boolean.toString(enabled), 24, TimeUnit.HOURS);
        } catch (Exception ex) {
            log.warn("system status cache write failed",
                    kv("module", "system"),
                    kv("event", "system.cache_error"),
                    kv("result", "failure"),
                    kv("error_code", ex.getClass().getSimpleName()));
        }
    }
}
