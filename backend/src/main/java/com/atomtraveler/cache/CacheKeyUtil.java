package com.atomtraveler.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.TreeMap;

/**
 * 缓存 Key 参数规范化与摘要工具：缓存 Key 中不保存原始用户输入。
 */
public final class CacheKeyUtil {

    private CacheKeyUtil() {
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte item : hash) {
                hex.append(String.format("%02x", item));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    /**
     * 对参数做键排序后序列化，保证相同参数得到相同摘要。
     */
    public static String canonicalJson(ObjectMapper objectMapper, Map<String, ?> params) {
        try {
            return objectMapper.writeValueAsString(new TreeMap<>(params));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("无法序列化缓存参数", ex);
        }
    }

    /**
     * 文本参数规范化：去除首尾空白并合并连续空白字符。
     */
    public static String normalizeText(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().replaceAll("[\\s\\u00A0\\u3000]+", " ");
    }

    /**
     * 路线起终点坐标规范化：去除多余前导/尾随 0，保留数值精度（不同于逆地理编码的固定 6 位小数）。
     */
    public static String normalizeCoordinateTuple(String value) {
        if (value == null) {
            return "";
        }
        String[] parts = value.split(",", -1);
        if (parts.length != 2) {
            return value.trim();
        }
        try {
            BigDecimal longitude = normalizeDecimal(parts[0].trim());
            BigDecimal latitude = normalizeDecimal(parts[1].trim());
            return longitude.toPlainString() + "," + latitude.toPlainString();
        } catch (NumberFormatException ex) {
            return value.trim();
        }
    }

    private static BigDecimal normalizeDecimal(String value) {
        BigDecimal decimal = new BigDecimal(value).stripTrailingZeros();
        return decimal.signum() == 0 ? BigDecimal.ZERO : decimal;
    }
}
