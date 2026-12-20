package com.atomtraveler.web;

import com.atomtraveler.exception.ApiException;
import com.atomtraveler.logging.LogSupport;
import com.atomtraveler.map.AmapService;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static net.logstash.logback.argument.StructuredArguments.kv;

@RestController
@RequestMapping("/api")
public class MapController {

    private static final Logger log = LoggerFactory.getLogger(MapController.class);

    private final AmapService amapService;

    public MapController(AmapService amapService) {
        this.amapService = amapService;
    }

    @PostMapping("/route-plan")
    @PreAuthorize("hasAuthority('mode:academic:access')")
    public JsonNode routePlan(@RequestBody(required = false) JsonNode body) {
        long startNanos = System.nanoTime();
        log.info("route plan started",
                kv("module", "route-plan"),
                kv("event", "route-plan.started"));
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
        JsonNode result = amapService.routePlan(originNode.asText(), destinationNode.asText(), mode);
        log.info("route plan completed",
                kv("module", "route-plan"),
                kv("event", "route-plan.completed"),
                kv("result", "success"),
                kv("mode", mode),
                kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
        return result;
    }

    @PostMapping("/place-search")
    @PreAuthorize("hasAuthority('mode:academic:access')")
    public JsonNode placeSearch(@RequestBody(required = false) JsonNode body) {
        String keyword = body != null && body.path("keyword").isTextual()
                ? body.get("keyword").asText().trim() : "";
        if (keyword.isEmpty() || keyword.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_place_request", "请输入有效的关键词。");
        }
        long startNanos = System.nanoTime();
        log.info("location query started",
                kv("module", "location-query"),
                kv("event", "location-query.started"));
        JsonNode result = amapService.placeSearch(keyword);
        log.info("location query completed",
                kv("module", "location-query"),
                kv("event", "location-query.completed"),
                kv("result", "success"),
                kv("count", result.path("pois").size()),
                kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
        return result;
    }

    @PostMapping("/travel-leg")
    @PreAuthorize("hasAuthority('mode:tourism:access')")
    public JsonNode travelLeg(@RequestBody(required = false) JsonNode body) {
        if (body == null || !body.path("start").isObject() || !body.path("end").isObject()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_route_request",
                    "请提供有效的起终点坐标和出行方式。");
        }
        String mode = body.path("mode").isTextual() ? body.get("mode").asText() : "";
        String city = body.path("city").isTextual() ? body.get("city").asText() : "";
        long startNanos = System.nanoTime();
        log.info("travel leg started",
                kv("module", "travel-leg"),
                kv("event", "travel-leg.started"),
                kv("mode", mode));
        JsonNode result = amapService.travelLeg(body.get("start"), body.get("end"), mode, city);
        log.info("travel leg completed",
                kv("module", "travel-leg"),
                kv("event", "travel-leg.completed"),
                kv("result", "success"),
                kv("mode", mode),
                kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
        return result;
    }
}
