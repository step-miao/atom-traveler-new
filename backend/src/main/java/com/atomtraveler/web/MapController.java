package com.atomtraveler.web;

import com.atomtraveler.exception.ApiException;
import com.atomtraveler.map.AmapService;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class MapController {

    private final AmapService amapService;

    public MapController(AmapService amapService) {
        this.amapService = amapService;
    }

    @PostMapping("/route-plan")
    @PreAuthorize("hasAuthority('route:plan')")
    public JsonNode routePlan(@RequestBody(required = false) JsonNode body) {
        JsonNode originNode = body == null ? null : body.get("origin");
        JsonNode destinationNode = body == null ? null : body.get("destination");
        JsonNode modeNode = body == null ? null : body.get("mode");
        if (originNode == null || !originNode.isTextual()
                || destinationNode == null || !destinationNode.isTextual()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_route_request",
                    "请提供有效的起终点坐标和出行方式。");
        }
        String mode = "driving";
        if (modeNode != null && !modeNode.isNull()) {
            if (!modeNode.isTextual()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_route_request",
                        "请提供有效的起终点坐标和出行方式。");
            }
            mode = modeNode.asText();
        }
        return amapService.routePlan(originNode.asText(), destinationNode.asText(), mode);
    }
}
