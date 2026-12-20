package com.atomtraveler.map;

import com.atomtraveler.cache.CacheKeyUtil;
import com.atomtraveler.cache.RedisCacheService;
import com.atomtraveler.config.AppProperties;
import com.atomtraveler.exception.ApiException;
import com.atomtraveler.logging.LogSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Service
public class AmapService {

    private static final Logger log = LoggerFactory.getLogger(AmapService.class);
    private static final Pattern COORDINATE = Pattern.compile("^-?\\d+(\\.\\d+)?,-?\\d+(\\.\\d+)?$");
    private static final Map<String, String> ROUTE_ENDPOINTS = Map.of(
            "driving", "/v3/direction/driving",
            "walking", "/v3/direction/walking",
            "cycling", "/v4/direction/bicycling"
    );
    private static final Map<String, String> TRAVEL_ENDPOINTS = Map.of(
            "driving", "/v5/direction/driving",
            "taxi", "/v5/direction/driving",
            "electric", "/v5/direction/driving",
            "transit", "/v3/direction/transit/integrated",
            "walking", "/v5/direction/walking",
            "cycling", "/v4/direction/bicycling",
            "motor", "/v5/direction/motor",
            "truck", "/v4/direction/truck"
    );

    private static final String ROUTE_KEY_VERSION = "v1";
    private static final int ROUTE_SCHEMA_VERSION = 1;
    private static final Duration ROUTE_TTL = Duration.ofHours(1);
    private static final Duration ROUTE_TTL_JITTER = Duration.ofMinutes(15);
    /** 上游连接 5s + 读取 15s，锁 TTL 留出 5s 余量。 */
    private static final Duration ROUTE_LOCK_TTL = Duration.ofSeconds(25);

    private final AppProperties properties;
    private final RedisCacheService cacheService;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public AmapService(AppProperties properties,
                       RedisCacheService cacheService,
                       ObjectMapper objectMapper) {
        this.properties = properties;
        this.cacheService = cacheService;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder()
                .baseUrl("https://restapi.amap.com")
                .requestFactory(factory)
                .build();
        if (!hasKey()) {
            log.warn("missing configuration",
                    kv("module", "config"),
                    kv("event", "config.missing"),
                    kv("result", "failure"),
                    kv("dependency", "amap"),
                    kv("error_code", "amap_key_missing"));
        }
    }

    public boolean hasKey() {
        return properties.getAmapKey() != null && !properties.getAmapKey().isBlank();
    }

    /**
     * 路线规划：校验参数、代调高德 Web 服务，并使用统一缓存层缓存成功响应。
     */
    public JsonNode routePlan(String origin, String destination, String mode) {
        if (origin == null || destination == null
                || !COORDINATE.matcher(origin).matches()
                || !COORDINATE.matcher(destination).matches()
                || !ROUTE_ENDPOINTS.containsKey(mode)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_route_request",
                    "请提供有效的起终点坐标和出行方式。");
        }
        if (!hasKey()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "amap_key_missing",
                    "后端未配置高德 Web 服务 Key。");
        }

        Map<String, Object> params = new TreeMap<>();
        params.put("origin", CacheKeyUtil.normalizeCoordinateTuple(origin));
        params.put("destination", CacheKeyUtil.normalizeCoordinateTuple(destination));
        params.put("mode", mode);
        String digest = CacheKeyUtil.sha256Hex(CacheKeyUtil.canonicalJson(objectMapper, params));
        String cacheKey = "cache:amap:route:" + ROUTE_KEY_VERSION + ":" + mode + ":" + digest;

        return cacheService.getOrLoad("amap-route", cacheKey, ROUTE_SCHEMA_VERSION,
                ROUTE_TTL, ROUTE_TTL_JITTER, ROUTE_LOCK_TTL,
                () -> fetchRoute(origin, destination, mode),
                this::isValidRouteResponse);
    }

    /**
     * 高德地点关键字查询代理：供前端地点查询/路线详情使用，API Key 仅保留在服务端。
     */
    public JsonNode placeSearch(String keyword) {
        if (!hasKey()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "amap_key_missing",
                    "后端未配置高德 Web 服务 Key。");
        }
        long startNanos = System.nanoTime();
        try {
            ResponseEntity<JsonNode> responseEntity = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/v3/place/text")
                            .queryParam("key", properties.getAmapKey())
                            .queryParam("keywords", keyword)
                            .build())
                    .retrieve()
                    .toEntity(JsonNode.class);
            JsonNode data = responseEntity.getBody();
            if (data == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "暂时无法连接高德地点服务。");
            }
            if (!"1".equals(data.path("status").asText())) {
                log.warn("external request failed",
                        kv("module", "external"),
                        kv("event", "external.request"),
                        kv("result", "failure"),
                        kv("dependency", "amap"),
                        kv("interface", "place.text"),
                        kv("status_code", responseEntity.getStatusCode().value()),
                        kv("error_code", "amap_search_failed"),
                        kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
                String info = data.path("info").asText("高德地点查询失败。");
                throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_search_failed", info);
            }
            log.info("external request completed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "success"),
                    kv("dependency", "amap"),
                    kv("interface", "place.text"),
                    kv("status_code", responseEntity.getStatusCode().value()),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            return data;
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            log.warn("external request failed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "failure"),
                    kv("dependency", "amap"),
                    kv("interface", "place.text"),
                    kv("status_code", ex.getStatusCode().value()),
                    kv("error_code", "http_" + ex.getStatusCode().value()),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "暂时无法连接高德地点服务。");
        } catch (RestClientException ex) {
            log.warn("external request failed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "failure"),
                    kv("dependency", "amap"),
                    kv("interface", "place.text"),
                    kv("error_code", LogSupport.isTimeout(ex) ? "timeout" : "connection_error"),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "暂时无法连接高德地点服务。");
        }
    }

    /**
     * 旅游模式分段路线规划代理（高德 v5/v4/v3 接口），返回前端需要的 paths/distance/duration/lines。
     */
    public JsonNode travelLeg(JsonNode start, JsonNode end, String mode, String city) {
        if (!TRAVEL_ENDPOINTS.containsKey(mode)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_route_request", "该出行方式尚未接入。");
        }
        double startLng = coordinate(start, "lng");
        double startLat = coordinate(start, "lat");
        double endLng = coordinate(end, "lng");
        double endLat = coordinate(end, "lat");
        if (startLng < -180 || startLng > 180 || endLng < -180 || endLng > 180
                || startLat < -90 || startLat > 90 || endLat < -90 || endLat > 90) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_route_request", "请提供有效的起终点坐标和出行方式。");
        }
        if (!hasKey()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "amap_key_missing",
                    "后端未配置高德 Web 服务 Key。");
        }
        String originCity = start.path("cityname").asText("");
        if (originCity.isBlank()) {
            originCity = city == null ? "" : city.trim();
        }
        String destinationCity = end.path("cityname").asText("");
        if (destinationCity.isBlank()) {
            destinationCity = city == null || city.isBlank() ? originCity : city.trim();
        }
        if ("transit".equals(mode) && originCity.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_city", "请先搜索所在城市，再规划公交地铁路线。");
        }
        String endpointInterface = "travel-leg." + mode;
        String path = TRAVEL_ENDPOINTS.get(mode);
        String origin = startLng + "," + startLat;
        String destination = endLng + "," + endLat;
        final String transitOriginCity = originCity;
        final String transitDestinationCity = destinationCity;
        long startNanos = System.nanoTime();
        JsonNode data;
        try {
            ResponseEntity<JsonNode> responseEntity = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path(path)
                                .queryParam("key", properties.getAmapKey())
                                .queryParam("origin", origin)
                                .queryParam("destination", destination)
                                .queryParam("show_fields", "cost,polyline");
                        if ("electric".equals(mode)) {
                            uriBuilder.queryParam("cartype", 1);
                        }
                        if ("truck".equals(mode)) {
                            uriBuilder.queryParam("size", 2).queryParam("showpolyline", 1);
                        }
                        if ("transit".equals(mode)) {
                            uriBuilder.queryParam("city", transitOriginCity)
                                    .queryParam("cityd", transitDestinationCity)
                                    .queryParam("extensions", "all");
                        }
                        return uriBuilder.build();
                    })
                    .retrieve()
                    .toEntity(JsonNode.class);
            data = responseEntity.getBody();
            if (data == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "高德路线服务暂时无法连接，请稍后重试。");
            }
            boolean success = "truck".equals(mode)
                    ? data.path("errcode").asInt(-1) == 0
                    : "1".equals(data.path("status").asText());
            if (!success) {
                log.warn("external request failed",
                        kv("module", "external"),
                        kv("event", "external.request"),
                        kv("result", "failure"),
                        kv("dependency", "amap"),
                        kv("interface", endpointInterface),
                        kv("status_code", responseEntity.getStatusCode().value()),
                        kv("error_code", "amap_route_failed"),
                        kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
                String info = data.path("info").asText(data.path("errmsg").asText("请检查接口权限和配额"));
                throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_route_failed",
                        "高德未返回路线：" + info + "。");
            }
            JsonNode parsed = parseTravelLeg(data, mode);
            log.info("external request completed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "success"),
                    kv("dependency", "amap"),
                    kv("interface", endpointInterface),
                    kv("status_code", responseEntity.getStatusCode().value()),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            return parsed;
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            log.warn("external request failed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "failure"),
                    kv("dependency", "amap"),
                    kv("interface", endpointInterface),
                    kv("status_code", ex.getStatusCode().value()),
                    kv("error_code", "http_" + ex.getStatusCode().value()),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "高德路线服务暂时无法连接，请稍后重试。");
        } catch (RestClientException ex) {
            log.warn("external request failed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "failure"),
                    kv("dependency", "amap"),
                    kv("interface", endpointInterface),
                    kv("error_code", LogSupport.isTimeout(ex) ? "timeout" : "connection_error"),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "高德路线服务暂时无法连接，请稍后重试。");
        }
    }

    private double coordinate(JsonNode point, String field) {
        JsonNode node = point == null ? null : point.get(field);
        double value;
        if (node != null && node.isNumber()) {
            value = node.asDouble();
        } else if (node != null && node.isTextual()) {
            try {
                value = Double.parseDouble(node.asText().trim());
            } catch (NumberFormatException ex) {
                value = Double.NaN;
            }
        } else {
            value = Double.NaN;
        }
        if (!Double.isFinite(value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_route_request", "请提供有效的起终点坐标和出行方式。");
        }
        return value;
    }

    private JsonNode parseTravelLeg(JsonNode data, String mode) {
        JsonNode route;
        if ("transit".equals(mode)) {
            route = data.path("route").path("transits").path(0);
        } else {
            route = data.path("route").path("paths").path(0);
            if (route.isMissingNode() || route.isNull()) {
                route = data.path("data").path("paths").path(0);
            }
        }
        ArrayNode paths = objectMapper.createArrayNode();
        List<String> busLineNames = new ArrayList<>();
        if ("transit".equals(mode)) {
            for (JsonNode segment : route.path("segments")) {
                for (JsonNode step : segment.path("walking").path("steps")) {
                    appendPolyline(step, paths);
                }
                for (JsonNode busline : segment.path("bus").path("buslines")) {
                    appendPolyline(busline, paths);
                    String name = busline.path("name").asText("");
                    if (!name.isEmpty()) {
                        busLineNames.add(name);
                    }
                }
            }
        } else {
            for (JsonNode step : route.path("steps")) {
                appendPolyline(step, paths);
            }
        }
        Double distance = readNumber(route.get("distance"));
        Double duration = readNumber(route.path("cost").get("duration"));
        if (duration == null) {
            duration = readNumber(route.get("duration"));
        }
        if (paths.size() == 0 || distance == null || duration == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_route_failed", "未找到可绘制的路线，请尝试更换出行方式。");
        }
        ObjectNode result = objectMapper.createObjectNode();
        result.set("paths", paths);
        result.put("distance", distance);
        result.put("duration", duration);
        result.put("lines", String.join(" → ", busLineNames));
        return result;
    }

    private void appendPolyline(JsonNode step, ArrayNode paths) {
        JsonNode polyline = step.get("polyline");
        if (polyline == null || !polyline.isTextual()) {
            return;
        }
        ArrayNode points = objectMapper.createArrayNode();
        for (String pair : polyline.asText().split(";")) {
            String[] parts = pair.split(",", -1);
            if (parts.length != 2) {
                continue;
            }
            try {
                double lng = Double.parseDouble(parts[0].trim());
                double lat = Double.parseDouble(parts[1].trim());
                if (Double.isFinite(lng) && Double.isFinite(lat)) {
                    ArrayNode point = objectMapper.createArrayNode();
                    point.add(lng);
                    point.add(lat);
                    points.add(point);
                }
            } catch (NumberFormatException ignored) {
                // 忽略非法坐标点
            }
        }
        if (points.size() > 1) {
            paths.add(points);
        }
    }

    private Double readNumber(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        double value;
        if (node.isNumber()) {
            value = node.asDouble();
        } else if (node.isTextual()) {
            try {
                value = Double.parseDouble(node.asText().trim());
            } catch (NumberFormatException ex) {
                return null;
            }
        } else {
            return null;
        }
        return Double.isFinite(value) ? value : null;
    }

    private JsonNode fetchRoute(String origin, String destination, String mode) {
        long startNanos = System.nanoTime();
        String endpointInterface = "route." + mode;
        String path = ROUTE_ENDPOINTS.get(mode);
        JsonNode data;
        try {
            ResponseEntity<JsonNode> responseEntity = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path(path)
                                .queryParam("key", properties.getAmapKey())
                                .queryParam("origin", origin)
                                .queryParam("destination", destination);
                        if ("cycling".equals(mode)) {
                            uriBuilder.queryParam("output", "json");
                        }
                        return uriBuilder.build();
                    })
                    .retrieve()
                    .toEntity(JsonNode.class);
            data = responseEntity.getBody();
            if (data == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "暂时无法连接高德路线服务。");
            }
            String effectiveStatus = effectiveStatus(data);
            if (!"1".equals(effectiveStatus)) {
                log.warn("external request failed",
                        kv("module", "external"),
                        kv("event", "external.request"),
                        kv("result", "failure"),
                        kv("dependency", "amap"),
                        kv("interface", endpointInterface),
                        kv("status_code", responseEntity.getStatusCode().value()),
                        kv("error_code", "amap_route_failed"),
                        kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
                String info = data.hasNonNull("info") && !data.get("info").asText().isEmpty()
                        ? data.get("info").asText()
                        : data.path("errmsg").asText("高德路线规划失败。");
                throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_route_failed", info);
            }
            log.info("external request completed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "success"),
                    kv("dependency", "amap"),
                    kv("interface", endpointInterface),
                    kv("status_code", responseEntity.getStatusCode().value()),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            return data;
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            log.warn("external request failed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "failure"),
                    kv("dependency", "amap"),
                    kv("interface", endpointInterface),
                    kv("status_code", ex.getStatusCode().value()),
                    kv("error_code", "http_" + ex.getStatusCode().value()),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "暂时无法连接高德路线服务。");
        } catch (RestClientException ex) {
            log.warn("external request failed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "failure"),
                    kv("dependency", "amap"),
                    kv("interface", endpointInterface),
                    kv("error_code", LogSupport.isTimeout(ex) ? "timeout" : "connection_error"),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "暂时无法连接高德路线服务。");
        }
    }

    /**
     * 只有成功且存在有效路线方案的高德响应才允许写入缓存。
     */
    private boolean isValidRouteResponse(JsonNode data) {
        if (data == null || !"1".equals(effectiveStatus(data))) {
            return false;
        }
        JsonNode paths = data.path("route").path("paths");
        if (!paths.isArray() || paths.size() == 0) {
            paths = data.path("data").path("paths");
        }
        return paths.isArray() && paths.size() > 0;
    }

    private String effectiveStatus(JsonNode data) {
        return data.has("status")
                ? data.get("status").asText()
                : (data.path("errcode").asInt(-1) == 0 ? "1" : "0");
    }

    /**
     * 逆地理编码原始响应，供轨迹分析规范化后缓存；失败返回 null，不中断整批分析。
     */
    public JsonNode reverseGeocodeRaw(double longitude, double latitude) {
        if (!hasKey()) {
            return null;
        }
        long startNanos = System.nanoTime();
        try {
            String location = String.format(java.util.Locale.ROOT, "%.6f,%.6f", longitude, latitude);
            ResponseEntity<JsonNode> responseEntity = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/v3/geocode/regeo")
                            .queryParam("key", properties.getAmapKey())
                            .queryParam("location", location)
                            .queryParam("extensions", "all")
                            .queryParam("radius", 500)
                            .queryParam("output", "JSON")
                            .build())
                    .retrieve()
                    .toEntity(JsonNode.class);
            JsonNode data = responseEntity.getBody();
            if (data != null && "1".equals(data.path("status").asText())) {
                log.info("external request completed",
                        kv("module", "external"),
                        kv("event", "external.request"),
                        kv("result", "success"),
                        kv("dependency", "amap"),
                        kv("interface", "regeo"),
                        kv("status_code", responseEntity.getStatusCode().value()),
                        kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            } else {
                log.warn("external request failed",
                        kv("module", "external"),
                        kv("event", "external.request"),
                        kv("result", "failure"),
                        kv("dependency", "amap"),
                        kv("interface", "regeo"),
                        kv("status_code", responseEntity.getStatusCode().value()),
                        kv("error_code", "amap_regeo_failed"),
                        kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            }
            return data;
        } catch (RestClientResponseException ex) {
            log.warn("external request failed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "failure"),
                    kv("dependency", "amap"),
                    kv("interface", "regeo"),
                    kv("status_code", ex.getStatusCode().value()),
                    kv("error_code", "http_" + ex.getStatusCode().value()),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            return null;
        } catch (Exception ex) {
            log.warn("external request failed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "failure"),
                    kv("dependency", "amap"),
                    kv("interface", "regeo"),
                    kv("error_code", LogSupport.isTimeout(ex) ? "timeout" : "connection_error"),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            return null;
        }
    }
}
