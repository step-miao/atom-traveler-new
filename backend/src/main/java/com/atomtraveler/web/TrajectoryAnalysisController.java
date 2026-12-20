package com.atomtraveler.web;

import com.atomtraveler.trajectory.TrajectoryAnalysisService;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/trajectory-analysis")
public class TrajectoryAnalysisController {

    private final TrajectoryAnalysisService trajectoryAnalysisService;

    public TrajectoryAnalysisController(TrajectoryAnalysisService trajectoryAnalysisService) {
        this.trajectoryAnalysisService = trajectoryAnalysisService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('trajectory:analyze')")
    public Map<String, Object> analyze(@RequestBody(required = false) JsonNode body) {
        return trajectoryAnalysisService.analyze(body);
    }
}
