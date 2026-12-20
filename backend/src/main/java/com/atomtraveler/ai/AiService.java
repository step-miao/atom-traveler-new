package com.atomtraveler.ai;

import com.atomtraveler.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SiliconFlow（OpenAI 兼容协议）调用封装。
 */
@Service
public class AiService {

    private final AppProperties properties;
    private final RestClient restClient;

    public AiService(AppProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(70));
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getSiliconflow().getBaseUrl())
                .requestFactory(factory);
        String apiKey = properties.getSiliconflow().getApiKey();
        if (apiKey != null && !apiKey.isBlank()) {
            builder.defaultHeader("Authorization", "Bearer " + apiKey);
        }
        this.restClient = builder.build();
    }

    public boolean isConfigured() {
        String apiKey = properties.getSiliconflow().getApiKey();
        return apiKey != null && !apiKey.isBlank();
    }

    /**
     * 调用聊天补全接口，返回 choices[0].message.content。
     */
    public String chat(String systemPrompt, String userPrompt, boolean jsonMode, Integer maxTokens) {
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
        JsonNode response = restClient.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(JsonNode.class);
        return response == null ? "" : response.path("choices").path(0).path("message").path("content").asText("");
    }
}
