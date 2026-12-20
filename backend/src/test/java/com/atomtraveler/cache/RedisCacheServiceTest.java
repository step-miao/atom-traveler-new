package com.atomtraveler.cache;

import com.atomtraveler.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisCacheServiceTest {

    @SuppressWarnings("unchecked")
    private StringRedisTemplate redisTemplate;
    @SuppressWarnings("unchecked")
    private ValueOperations<String, String> valueOperations;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private AppProperties properties;
    private CacheMetrics metrics;

    private RedisCacheService newService() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        properties = new AppProperties();
        metrics = new CacheMetrics();
        return new RedisCacheService(redisTemplate, objectMapper, metrics, properties);
    }

    @Test
    void writesEnvelopeAndTtlWithJitter() throws Exception {
        RedisCacheService service = newService();
        ObjectNode data = objectMapper.createObjectNode().put("value", "ok");
        Duration baseTtl = Duration.ofHours(1);
        Duration jitter = Duration.ofMinutes(15);

        JsonNode result = service.getOrLoad("amap-route", "cache:test:small", 1,
                baseTtl, jitter, Duration.ofSeconds(25), () -> data, value -> true);

        assertEquals("ok", result.path("value").asText());
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
        verify(valueOperations).set(anyString(), payload.capture(), ttl.capture());
        assertTrue(ttl.getValue().compareTo(baseTtl) >= 0);
        assertTrue(ttl.getValue().compareTo(baseTtl.plus(jitter)) <= 0);
        JsonNode envelope = objectMapper.readTree(payload.getValue());
        assertEquals(1, envelope.path("schemaVersion").asInt());
        assertTrue(envelope.path("cachedAt").isTextual());
        assertEquals("ok", envelope.path("data").path("value").asText());
    }

    @Test
    @SuppressWarnings("unchecked")
    void skipsOversizedValueButStillReturnsResult() {
        RedisCacheService service = newService();
        properties.getCache().setMaxValueBytes(512);
        ObjectNode huge = objectMapper.createObjectNode().put("blob", "x".repeat(4096));

        JsonNode result = service.getOrLoad("spot-analysis", "cache:test:large", 1,
                Duration.ofDays(7), Duration.ofHours(24), Duration.ofSeconds(35), () -> huge, value -> true);

        assertEquals(4096, result.path("blob").asText().length());
        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> stats = (java.util.Map<String, Object>) metrics.snapshot().get("spot-analysis");
        assertEquals(1L, stats.get("cacheWriteFailures"));
        assertEquals(0L, stats.get("cacheWrites"));
    }

    @Test
    void doesNotCacheNullLoaderResult() {
        RedisCacheService service = newService();
        JsonNode result = service.getOrLoad("amap-regeo", "cache:test:empty", 1,
                Duration.ofHours(24), Duration.ofHours(2), Duration.ofSeconds(25), () -> null, value -> true);
        assertEquals(null, result);
        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }
}
