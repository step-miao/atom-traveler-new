package com.atomtraveler.map;

import com.atomtraveler.config.AppProperties;
import com.atomtraveler.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class AmapService {

    private static final Logger log = LoggerFactory.getLogger(AmapService.class);
    private static final Pattern COORDINATE = Pattern.compile("^-?\\d+(\\.\\d+)?,-?\\d+(\\.\\d+)?$");
    private static final Map<String, String> ROUTE_ENDPOINTS = Map.of(
            "driving", "/v3/direction/driving",
            "walking", "/v3/direction/walking",
            "cycling", "/v4/direction/bicycling"
    );
    private static final String ROUTE_CACHE_PREFIX = "atom:amap:route:";

    private final AppProperties properties;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public AmapService(AppProperties properties,
                       StringRedisTemplate redisTemplate,
                       ObjectMapper objectMapper) {
        this.properties = properties;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder()
                .baseUrl("https://restapi.amap.com")
                .requestFactory(factory)
                .build();
    }

    public boolean hasKey() {
        return properties.getAmapKey() != null && !properties.getAmapKey().isBlank();
    }

    /**
     * 路线规划：校验参数、代调高德 Web 服务，并使用 Redis 缓存成功的响应。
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

        String cacheKey = ROUTE_CACHE_PREFIX + mode + ":" + origin + ":" + destination;
        JsonNode cached = readCache(cacheKey);
        if (cached != null) {
            log.debug("命中路线缓存：{}", cacheKey);
            return cached;
        }

        String path = ROUTE_ENDPOINTS.get(mode);
        JsonNode data;
        try {
            data = restClient.get()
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
                    .body(JsonNode.class);
        } catch (RestClientException ex) {
            log.warn("调用高德路线服务失败：{}", ex.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "暂时无法连接高德路线服务。");
        }
        if (data == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_unavailable", "暂时无法连接高德路线服务。");
        }

        String effectiveStatus = data.has("status")
                ? data.get("status").asText()
                : (data.path("errcode").asInt(-1) == 0 ? "1" : "0");
        if (!"1".equals(effectiveStatus)) {
            String info = data.hasNonNull("info") && !data.get("info").asText().isEmpty()
                    ? data.get("info").asText()
                    : data.path("errmsg").asText("高德路线规划失败。");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "amap_route_failed", info);
        }
        writeCache(cacheKey, data);
        return data;
    }

    /**
     * 逆地理编码，供轨迹分析补充地址、区域和附近 POI；失败返回 null，不中断整批分析。
     */
    public JsonNode reverseGeocode(double longitude, double latitude) {
        if (!hasKey()) {
            return null;
        }
        try {
            String location = String.format(java.util.Locale.ROOT, "%.6f,%.6f", longitude, latitude);
            return restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/v3/geocode/regeo")
                            .queryParam("key", properties.getAmapKey())
                            .queryParam("location", location)
                            .queryParam("extensions", "all")
                            .queryParam("radius", 500)
                            .queryParam("output", "JSON")
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
        } catch (Exception ex) {
            log.debug("高德逆地理编码失败：{}", ex.getMessage());
            return null;
        }
    }

    private JsonNode readCache(String key) {
        try {
            String cached = redisTemplate.opsForValue().get(key);
            if (cached != null) {
                return objectMapper.readTree(cached);
            }
        } catch (Exception ex) {
            log.warn("读取路线 Redis 缓存失败：{}", ex.getMessage());
        }
        return null;
    }

    private void writeCache(String key, JsonNode data) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(data), Duration.ofMinutes(10));
        } catch (Exception ex) {
            log.warn("写入路线 Redis 缓存失败：{}", ex.getMessage());
        }
    }
}
