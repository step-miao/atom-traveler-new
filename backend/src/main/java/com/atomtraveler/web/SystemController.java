package com.atomtraveler.web;

import com.atomtraveler.system.SystemSettingService;
import com.atomtraveler.logging.RequestIdFilter;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class SystemController {

    private final SystemSettingService systemSettingService;

    public SystemController(SystemSettingService systemSettingService) {
        this.systemSettingService = systemSettingService;
    }

    @GetMapping("/system/status")
    public Map<String, Object> status() {
        return Map.of("enabled", systemSettingService.isEnabled());
    }

    @PostMapping("/admin/system-status")
    @PreAuthorize("hasAuthority('system:manage')")
    public ResponseEntity<Map<String, Object>> updateSystemStatus(@RequestBody(required = false) JsonNode body) {
        if (body == null || !body.has("enabled") || !body.get("enabled").isBoolean()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "enabled 必须是布尔值。",
                    "request_id", String.valueOf(RequestIdFilter.currentRequestId())));
        }
        boolean enabled = systemSettingService.update(body.get("enabled").asBoolean());
        return ResponseEntity.ok(Map.of("enabled", enabled));
    }
}
