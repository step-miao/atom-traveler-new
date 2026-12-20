package com.atomtraveler.web;

import com.atomtraveler.cache.RedisCacheService;
import com.atomtraveler.logging.RequestIdFilter;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 缓存运维接口：查看三类缓存的命中/回源/耗时/错误统计，按业务前缀清理缓存。
 */
@RestController
@RequestMapping("/api/admin/cache")
@PreAuthorize("hasAuthority('system:manage')")
public class CacheAdminController {

    private static final Map<String, String> PREFIXES = Map.of(
            "amap-regeo", "cache:amap:regeo:v1:*",
            "amap-route", "cache:amap:route:v1:*",
            "spot-analysis", "cache:spot-analysis:v1:*"
    );

    private final RedisCacheService cacheService;

    public CacheAdminController(RedisCacheService cacheService) {
        this.cacheService = cacheService;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return cacheService.statsSnapshot();
    }

    @PostMapping("/evict")
    public ResponseEntity<Map<String, Object>> evict(@RequestBody(required = false) JsonNode body) {
        String business = body != null && body.path("business").isTextual()
                ? body.get("business").asText() : "";
        String pattern = PREFIXES.get(business);
        if (pattern == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "business 必须是 amap-regeo、amap-route 或 spot-analysis。",
                            "request_id", String.valueOf(RequestIdFilter.currentRequestId())));
        }
        try {
            long deleted = cacheService.evictByPattern(pattern);
            return ResponseEntity.ok(Map.of("business", business, "deleted", deleted));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "redis_unavailable", "message", "清理缓存失败，请检查 Redis。",
                            "request_id", String.valueOf(RequestIdFilter.currentRequestId())));
        }
    }
}
