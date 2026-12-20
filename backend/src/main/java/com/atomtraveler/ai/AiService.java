package com.atomtraveler.ai;

import com.atomtraveler.config.AppProperties;
import com.atomtraveler.logging.LogSupport;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * SiliconFlow（OpenAI 兼容协议）调用封装。
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private final AppProperties properties;

    public AiService(AppProperties properties) {
        this.properties = properties;
        if (!isConfigured()) {
            log.warn("missing configuration",
                    kv("module", "config"),
                    kv("event", "config.missing"),
                    kv("result", "failure"),
                    kv("dependency", "siliconflow"),
                    kv("error_code", "siliconflow_api_key_missing"));
        }
    }

    public boolean isConfigured() {
        String apiKey = properties.getSiliconflow().getApiKey();
        return apiKey != null && !apiKey.isBlank();
    }

    /**
     * 调用聊天补全接口，返回 choices[0].message.content。
     * 日志只记录依赖类别、接口类别、结果、状态码与耗时，不记录提示词或响应正文。
     */
    public String chat(String systemPrompt, String userPrompt, boolean jsonMode, Integer maxTokens, Duration timeout) {
        long startNanos = System.nanoTime();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        long connectSeconds = Math.max(1, Math.min(5, timeout.toSeconds()));
        factory.setConnectTimeout(Duration.ofSeconds(connectSeconds));
        factory.setReadTimeout(timeout);
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getSiliconflow().getBaseUrl())
                .requestFactory(factory);
        String apiKey = properties.getSiliconflow().getApiKey();
        if (apiKey != null && !apiKey.isBlank()) {
            builder.defaultHeader("Authorization", "Bearer " + apiKey);
        }
        RestClient restClient = builder.build();
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", properties.getSiliconflow().getModel());
        if (jsonMode) {
            request.put("response_format", Map.of("type", "json_object"));
        }
        if (maxTokens != null) {
            request.put("max_tokens", maxTokens);
        }
        request.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)
        ));
        try {
            ResponseEntity<JsonNode> responseEntity = restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .toEntity(JsonNode.class);
            JsonNode response = responseEntity.getBody();
            log.info("external request completed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "success"),
                    kv("dependency", "siliconflow"),
                    kv("interface", "chat.completions"),
                    kv("status_code", responseEntity.getStatusCode().value()),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            return response == null ? "" : response.path("choices").path(0).path("message").path("content").asText("");
        } catch (RestClientResponseException ex) {
            log.warn("external request failed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "failure"),
                    kv("dependency", "siliconflow"),
                    kv("interface", "chat.completions"),
                    kv("status_code", ex.getStatusCode().value()),
                    kv("error_code", "http_" + ex.getStatusCode().value()),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            throw ex;
        } catch (Exception ex) {
            String errorCode = isTimeout(ex) ? "timeout"
                    : (ex instanceof ResourceAccessException ? "connection_error" : ex.getClass().getSimpleName());
            log.warn("external request failed",
                    kv("module", "external"),
                    kv("event", "external.request"),
                    kv("result", "failure"),
                    kv("dependency", "siliconflow"),
                    kv("interface", "chat.completions"),
                    kv("error_code", errorCode),
                    kv("duration_ms", LogSupport.elapsedMillis(startNanos)));
            throw ex;
        }
    }

    private boolean isTimeout(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
