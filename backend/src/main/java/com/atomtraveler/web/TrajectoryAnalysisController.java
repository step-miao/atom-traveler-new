package com.atomtraveler.web;

import com.atomtraveler.logging.LogSupport;
import com.atomtraveler.trajectory.TrajectoryAnalysisService;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static net.logstash.logback.argument.StructuredArguments.kv;

@RestController
@RequestMapping("/api/trajectory-analysis")
public class TrajectoryAnalysisController {

    private static final Logger log = LoggerFactory.getLogger(TrajectoryAnalysisController.class);

    private final TrajectoryAnalysisService trajectoryAnalysisService;

    public TrajectoryAnalysisController(TrajectoryAnalysisService trajectoryAnalysisService) {
        this.trajectoryAnalysisService = trajectoryAnalysisService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('mode:academic:access')")
    public Map<String, Object> analyze(@RequestBody(required = false) JsonNode body) {
        int count = body != null && body.path("tracks").isArray() ? body.path("tracks").size() : 0;
        long startNanos = System.nanoTime();
        log.info("trajectory analysis started",
                kv("module", "trajectory-analysis"),
                kv("event", "trajectory-analysis.started"),
                kv("task_type", "trajectory-analysis"),
                kv("count", count));
        Map<String, Object> result = trajectoryAnalysisService.analyze(body);
        int successCount = result.get("results") instanceof List<?> list ? list.size() : 0;
        log.info("trajectory analysis completed",
                kv("module", "trajectory-analysis"),
                kv("event", "trajectory-analysis.completed"),
                kv("result", "success"),
                kv("task_type", "trajectory-analysis"),
                kv("count", count),
                kv("success_count", successCount),
                kv("failure_count", Math.max(0, count - successCount)),
                kv("fallback_used", Boolean.TRUE.equals(result.get("fallback_used"))),
                kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
        return result;
    }
}
