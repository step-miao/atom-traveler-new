package com.atomtraveler.trajectory;

import com.atomtraveler.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/path-completion")
public class PathCompletionController {

    private static final Logger log = LoggerFactory.getLogger(PathCompletionController.class);

    private final TrajectoryModel trajectoryModel;

    public PathCompletionController(TrajectoryModel trajectoryModel) {
        this.trajectoryModel = trajectoryModel;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('path:complete')")
    public Map<String, Object> complete(@RequestBody(required = false) JsonNode body) {
        JsonNode paths = body == null ? null : body.get("paths");
        if (paths == null || !paths.isArray() || paths.size() < 1 || paths.size() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_paths", "请提交 1–100 条轨迹。");
        }
        List<Map<String, Object>> results = new ArrayList<>();
        String model = null;
        for (int index = 0; index < paths.size(); index++) {
            JsonNode pathItem = paths.get(index);
            String trackId;
            if (pathItem != null && pathItem.isObject()
                    && pathItem.hasNonNull("track_id")) {
                trackId = pathItem.get("track_id").asText();
            } else {
                trackId = String.valueOf(index + 1);
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("track_id", trackId);
            try {
                JsonNode points = pathItem != null && pathItem.isObject() ? pathItem.get("points") : null;
                Map<String, Object> completed = trajectoryModel.complete(points);
                item.putAll(completed);
                if (model == null && completed.get("model") != null) {
                    model = String.valueOf(completed.get("model"));
                }
            } catch (Exception ex) {
                log.warn("轨迹补全失败：track_id={}, reason={}", trackId, ex.getMessage());
                item.put("error", ex.getMessage() == null ? "轨迹补全失败。" : ex.getMessage());
            }
            results.add(item);
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("results", results);
        response.put("model", model == null ? "bigru_variable" : model);
        return response;
    }
}
