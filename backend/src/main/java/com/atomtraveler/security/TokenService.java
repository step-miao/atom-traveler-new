package com.atomtraveler.security;

import com.atomtraveler.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * 轻量 HMAC-SHA256 Token（JWT 格式）：载荷包含 uid/sub/iat/exp/sid/tv，不包含密码或密钥。
 * Token 放在 HttpOnly Cookie 中，服务端通过 Redis 会话与 users.token_version 做即时撤销校验。
 */
@Component
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
    private static final String ALGORITHM = "HmacSHA256";

    private final ObjectMapper objectMapper;
    private final byte[] secret;
    private final Duration ttl;

    public TokenService(AppProperties properties, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        String configured = properties.getSecurity().getTokenSecret();
        if (configured == null || configured.isBlank()) {
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            configured = ENCODER.encodeToString(random);
            log.warn("missing configuration",
                    kv("module", "config"),
                    kv("event", "config.missing"),
                    kv("result", "failure"),
                    kv("dependency", "token_secret"),
                    kv("error_code", "token_secret_missing"));
        }
        this.secret = configured.getBytes(StandardCharsets.UTF_8);
        int hours = properties.getSecurity().getTokenTtlHours();
        this.ttl = Duration.ofHours(hours > 0 ? hours : 12);
    }

    public Duration getTtl() {
        return ttl;
    }

    public IssuedToken issue(Long userId, String username, int tokenVersion) {
        String sessionId = UUID.randomUUID().toString();
        long now = Instant.now().getEpochSecond();
        long expiresAt = now + ttl.getSeconds();
        try {
            ObjectNode header = objectMapper.createObjectNode();
            header.put("alg", "HS256");
            header.put("typ", "JWT");
            ObjectNode payload = objectMapper.createObjectNode();
            payload.put("sub", username);
            payload.put("uid", userId);
            payload.put("tv", tokenVersion);
            payload.put("iat", now);
            payload.put("exp", expiresAt);
            payload.put("sid", sessionId);
            String encodedHeader = ENCODER.encodeToString(objectMapper.writeValueAsBytes(header));
            String encodedPayload = ENCODER.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = encodedHeader + "." + encodedPayload;
            String signature = ENCODER.encodeToString(hmac(signingInput));
            return new IssuedToken(signingInput + "." + signature, sessionId, Instant.ofEpochSecond(expiresAt), ttl);
        } catch (Exception ex) {
            throw new IllegalStateException("Token 签发失败", ex);
        }
    }

    public Claims parse(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidTokenException();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new InvalidTokenException();
        }
        try {
            String signingInput = parts[0] + "." + parts[1];
            byte[] expected = hmac(signingInput);
            byte[] actual = DECODER.decode(parts[2]);
            if (!MessageDigest.isEqual(expected, actual)) {
                throw new InvalidTokenException();
            }
            JsonNode header = objectMapper.readTree(DECODER.decode(parts[0]));
            if (header == null || !"HS256".equals(header.path("alg").asText())) {
                throw new InvalidTokenException();
            }
            JsonNode payload = objectMapper.readTree(DECODER.decode(parts[1]));
            if (payload == null) {
                throw new InvalidTokenException();
            }
            long expiresAt = payload.path("exp").asLong(0);
            if (expiresAt <= Instant.now().getEpochSecond()) {
                throw new InvalidTokenException();
            }
            Long userId = payload.hasNonNull("uid") ? payload.get("uid").asLong() : null;
            String username = payload.path("sub").asText("");
            String sessionId = payload.path("sid").asText("");
            if (userId == null || username.isBlank() || sessionId.isBlank()) {
                throw new InvalidTokenException();
            }
            return new Claims(userId, username, payload.path("tv").asInt(0), sessionId,
                    payload.path("iat").asLong(0), expiresAt);
        } catch (InvalidTokenException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new InvalidTokenException();
        }
    }

    private byte[] hmac(String input) throws Exception {
        Mac mac = Mac.getInstance(ALGORITHM);
        mac.init(new SecretKeySpec(secret, ALGORITHM));
        return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
    }

    public record IssuedToken(String token, String sessionId, Instant expiresAt, Duration ttl) {
    }

    public record Claims(Long userId, String username, int tokenVersion, String sessionId,
                         long issuedAt, long expiresAt) {
    }

    public static class InvalidTokenException extends RuntimeException {
        public InvalidTokenException() {
            super("invalid token");
        }
    }
}
