package com.atomtraveler.trajectory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 轨迹补全 BiGRU 模型（由原 Node 版 trajectory-model.js 迁移）。
 * 权重来自 classpath:model/agent3-weights.json。
 */
@Component
public class TrajectoryModel {

    private static final double EARTH_RADIUS_M = 6371008.8;
    private static final DateTimeFormatter ISO_MILLIS = DateTimeFormatter
            .ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
            .withZone(ZoneOffset.UTC);
    private static final List<DateTimeFormatter> LOCAL_FORMATTERS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")
    );

    private final Map<String, double[]> state = new HashMap<>();
    private final String modelName;
    private final String modelVersion;
    private final double positionScaleM;
    private final int hiddenSize;
    private final int numLayers;
    private final int inputSize;
    private final int maxContext;
    private final int maxGap;
    private final int maxTotal;
    private final long samplingIntervalMillis;

    public TrajectoryModel(ObjectMapper objectMapper) {
        JsonNode root;
        try (InputStream input = new ClassPathResource("model/agent3-weights.json").getInputStream()) {
            root = objectMapper.readTree(input);
        } catch (IOException ex) {
            throw new IllegalStateException("无法读取轨迹补全模型权重 model/agent3-weights.json", ex);
        }
        this.modelName = root.path("model_name").asText("variable_bigru_5s");
        this.modelVersion = root.path("model_version").asText("");
        this.positionScaleM = root.path("position_scale_m").asDouble();
        JsonNode modelConfig = root.path("model_config");
        this.inputSize = modelConfig.path("input_size").asInt(7);
        this.hiddenSize = modelConfig.path("hidden_size").asInt(64);
        this.numLayers = modelConfig.path("num_layers").asInt(2);
        JsonNode supported = root.path("supported_config");
        this.maxContext = supported.path("context_each_side").get(1).asInt(15);
        this.maxGap = supported.path("missing_points").get(1).asInt(12);
        this.maxTotal = supported.path("max_total_points").asInt(42);
        this.samplingIntervalMillis = supported.path("sampling_interval_seconds").asLong(5) * 1000L;

        JsonNode weights = root.path("state");
        weights.fields().forEachRemaining(entry -> {
            JsonNode array = entry.getValue();
            double[] values = new double[array.size()];
            for (int i = 0; i < array.size(); i++) {
                values[i] = array.get(i).asDouble();
            }
            state.put(entry.getKey(), values);
        });
    }

    private static final class ParsedPoint {
        long timestamp;
        Double longitude;
        Double latitude;
        boolean filled;

        ParsedPoint(long timestamp, Double longitude, Double latitude, boolean filled) {
            this.timestamp = timestamp;
            this.longitude = longitude;
            this.latitude = latitude;
            this.filled = filled;
        }
    }

    private record Xy(double x, double y) {
    }

    /**
     * 校验并补全一条轨迹，返回与 Node 版 completeTrajectory 相同的结构。
     */
    public Map<String, Object> complete(JsonNode points) {
        if (points == null || !points.isArray() || points.size() < 1 || points.size() > 10000) {
            throw new IllegalArgumentException("一条轨迹需要 1–10,000 行采样点。");
        }
        List<ParsedPoint> parsed = new ArrayList<>();
        for (int index = 0; index < points.size(); index++) {
            JsonNode point = points.get(index);
            if (point == null || !point.isObject()) {
                throw new IllegalArgumentException("第 " + (index + 1) + " 行时间格式无效。");
            }
            long timestamp = parseTimestamp(point.get("timestamp"), index);
            JsonNode lonNode = point.get("longitude");
            JsonNode latNode = point.get("latitude");
            boolean hasLongitude = hasCoordinate(lonNode);
            boolean hasLatitude = hasCoordinate(latNode);
            if (hasLongitude != hasLatitude) {
                throw new IllegalArgumentException("第 " + (index + 1) + " 行经度和纬度必须同时填写或同时留空。");
            }
            if (!hasLongitude) {
                parsed.add(new ParsedPoint(timestamp, null, null, true));
                continue;
            }
            double longitude = parseCoordinate(lonNode, index);
            double latitude = parseCoordinate(latNode, index);
            if (longitude < -180 || longitude > 180 || latitude < -90 || latitude > 90) {
                throw new IllegalArgumentException("第 " + (index + 1) + " 行经纬度超出有效范围。");
            }
            parsed.add(new ParsedPoint(timestamp, longitude, latitude, false));
        }

        for (int index = 1; index < parsed.size(); index++) {
            if (parsed.get(index).timestamp - parsed.get(index - 1).timestamp != samplingIntervalMillis) {
                throw new IllegalArgumentException("采样时间必须按升序排列，且相邻行间隔严格为 5 秒。");
            }
        }

        int filledCount = 0;
        for (int index = 0; index < parsed.size(); ) {
            if (!parsed.get(index).filled) {
                index++;
                continue;
            }
            int start = index;
            while (index < parsed.size() && parsed.get(index).filled) {
                index++;
            }
            int end = index;
            List<Xy> left = new ArrayList<>();
            for (int cursor = start - 1; cursor >= 0 && left.size() < maxContext && !parsed.get(cursor).filled; cursor--) {
                left.add(0, new Xy(parsed.get(cursor).longitude, parsed.get(cursor).latitude));
            }
            List<Xy> right = new ArrayList<>();
            for (int cursor = end; cursor < parsed.size() && right.size() < maxContext && !parsed.get(cursor).filled; cursor++) {
                right.add(new Xy(parsed.get(cursor).longitude, parsed.get(cursor).latitude));
            }
            List<Xy> predicted = predictGap(left, right, end - start);
            for (int offset = 0; offset < predicted.size(); offset++) {
                ParsedPoint target = parsed.get(start + offset);
                target.longitude = predicted.get(offset).x();
                target.latitude = predicted.get(offset).y();
                filledCount++;
            }
        }

        List<Map<String, Object>> outputPoints = new ArrayList<>();
        for (ParsedPoint point : parsed) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("timestamp", ISO_MILLIS.format(Instant.ofEpochMilli(point.timestamp)));
            item.put("longitude", round7(point.longitude));
            item.put("latitude", round7(point.latitude));
            item.put("filled", point.filled);
            outputPoints.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("points", outputPoints);
        result.put("filledCount", filledCount);
        result.put("model", modelName);
        result.put("model_version", modelVersion);
        return result;
    }

    private boolean hasCoordinate(JsonNode node) {
        if (node == null || node.isNull()) {
            return false;
        }
        return !(node.isTextual() && node.asText().isEmpty());
    }

    private double parseCoordinate(JsonNode node, int index) {
        double value;
        if (node.isNumber()) {
            value = node.asDouble();
        } else if (node.isTextual()) {
            try {
                value = Double.parseDouble(node.asText().trim());
            } catch (NumberFormatException ex) {
                value = Double.NaN;
            }
        } else {
            value = Double.NaN;
        }
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("第 " + (index + 1) + " 行经纬度超出有效范围。");
        }
        return value;
    }

    private long parseTimestamp(JsonNode node, int index) {
        if (node == null || node.isNull()) {
            throw new IllegalArgumentException("第 " + (index + 1) + " 行时间格式无效。");
        }
        if (node.isNumber()) {
            double value = node.asDouble();
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("第 " + (index + 1) + " 行时间格式无效。");
            }
            return (long) value;
        }
        if (!node.isTextual()) {
            throw new IllegalArgumentException("第 " + (index + 1) + " 行时间格式无效。");
        }
        String text = node.asText().trim();
        try {
            return Instant.parse(text).toEpochMilli();
        } catch (Exception ignored) {
            // 继续尝试其他常见格式
        }
        try {
            return OffsetDateTime.parse(text).toInstant().toEpochMilli();
        } catch (Exception ignored) {
            // 继续
        }
        try {
            return ZonedDateTime.parse(text).toInstant().toEpochMilli();
        } catch (Exception ignored) {
            // 继续
        }
        for (DateTimeFormatter formatter : LOCAL_FORMATTERS) {
            try {
                LocalDateTime dateTime = LocalDateTime.parse(text, formatter);
                return dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            } catch (Exception ignored) {
                // 尝试下一个格式
            }
        }
        try {
            LocalDate date = LocalDate.parse(text);
            return date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (Exception ignored) {
            // 忽略
        }
        throw new IllegalArgumentException("第 " + (index + 1) + " 行时间格式无效。");
    }

    private List<Xy> predictGap(List<Xy> leftPoints, List<Xy> rightPoints, int gapLength) {
        if (gapLength < 1 || gapLength > maxGap) {
            throw new IllegalArgumentException("每个连续缺口必须为 1–" + maxGap + " 个采样点。");
        }
        if (leftPoints.isEmpty() && rightPoints.isEmpty()) {
            throw new IllegalArgumentException("缺失点前后都没有有效坐标，模型无法推断。");
        }
        if (leftPoints.size() + gapLength + rightPoints.size() > maxTotal) {
            throw new IllegalArgumentException("模型输入窗口最多 " + maxTotal + " 个采样点。");
        }

        Xy anchor = !leftPoints.isEmpty() ? leftPoints.get(leftPoints.size() - 1) : rightPoints.get(0);
        List<Xy> leftXy = leftPoints.stream().map(point -> toLocal(point, anchor)).toList();
        List<Xy> rightXy = rightPoints.stream().map(point -> toLocal(point, anchor)).toList();
        List<Xy> baseline = new ArrayList<>();
        if (!leftXy.isEmpty() && !rightXy.isEmpty()) {
            Xy start = leftXy.get(leftXy.size() - 1);
            Xy end = rightXy.get(0);
            for (int index = 0; index < gapLength; index++) {
                double weight = (index + 1.0) / (gapLength + 1.0);
                baseline.add(new Xy(start.x() + (end.x() - start.x()) * weight,
                        start.y() + (end.y() - start.y()) * weight));
            }
        } else if (!leftXy.isEmpty()) {
            Xy previous = leftXy.size() > 1 ? leftXy.get(leftXy.size() - 2) : leftXy.get(0);
            Xy current = leftXy.get(leftXy.size() - 1);
            double velocityX = current.x() - previous.x();
            double velocityY = current.y() - previous.y();
            for (int index = 0; index < gapLength; index++) {
                baseline.add(new Xy(current.x() + (index + 1) * velocityX,
                        current.y() + (index + 1) * velocityY));
            }
        } else {
            Xy first = rightXy.get(0);
            Xy next = rightXy.size() > 1 ? rightXy.get(1) : first;
            double velocityX = next.x() - first.x();
            double velocityY = next.y() - first.y();
            for (int index = 0; index < gapLength; index++) {
                baseline.add(new Xy(first.x() - (gapLength - index) * velocityX,
                        first.y() - (gapLength - index) * velocityY));
            }
        }

        List<Xy> sequence = new ArrayList<>();
        sequence.addAll(leftXy);
        sequence.addAll(baseline);
        sequence.addAll(rightXy);
        int gapStart = leftXy.size();
        double[][] features = new double[sequence.size()][7];
        for (int index = 0; index < sequence.size(); index++) {
            Xy xy = sequence.get(index);
            double velocityX = index > 0 ? xy.x() - sequence.get(index - 1).x() : 0;
            double velocityY = index > 0 ? xy.y() - sequence.get(index - 1).y() : 0;
            features[index][0] = xy.x() / positionScaleM;
            features[index][1] = xy.y() / positionScaleM;
            features[index][2] = index >= gapStart && index < gapStart + gapLength ? 0 : 1;
            features[index][3] = (index - leftXy.size()) / 15.0;
            features[index][4] = 0;
            features[index][5] = velocityX / positionScaleM;
            features[index][6] = velocityY / positionScaleM;
        }
        double[][] residual = runNetwork(features);
        List<Xy> predicted = new ArrayList<>();
        for (int index = 0; index < baseline.size(); index++) {
            Xy xy = baseline.get(index);
            double[] offset = residual[gapStart + index];
            predicted.add(toWgs84(xy.x() + offset[0] * positionScaleM,
                    xy.y() + offset[1] * positionScaleM, anchor));
        }
        return predicted;
    }

    private double[][] runNetwork(double[][] features) {
        double[][] sequence = features;
        for (int layer = 0; layer < numLayers; layer++) {
            double[][] forward = gruLayer(sequence, layer, false);
            double[][] reverse = gruLayer(sequence, layer, true);
            double[][] next = new double[sequence.length][];
            for (int index = 0; index < sequence.length; index++) {
                double[] row = new double[forward[index].length + reverse[index].length];
                System.arraycopy(forward[index], 0, row, 0, forward[index].length);
                System.arraycopy(reverse[index], 0, row, forward[index].length, reverse[index].length);
                next[index] = row;
            }
            sequence = next;
        }
        double[] gamma = state.get("head.0.weight");
        double[] beta = state.get("head.0.bias");
        double[] headWeight = state.get("head.1.weight");
        double[] headBias = state.get("head.1.bias");
        int width = sequence[0].length;
        double[][] output = new double[sequence.length][2];
        for (int rowIndex = 0; rowIndex < sequence.length; rowIndex++) {
            double[] row = sequence[rowIndex];
            double mean = 0;
            for (double value : row) {
                mean += value / width;
            }
            double variance = 0;
            for (double value : row) {
                variance += Math.pow(value - mean, 2) / width;
            }
            double[] normalized = new double[width];
            for (int index = 0; index < width; index++) {
                normalized[index] = ((row[index] - mean) / Math.sqrt(variance + 1e-5)) * gamma[index] + beta[index];
            }
            for (int out = 0; out < 2; out++) {
                double value = headBias[out];
                for (int index = 0; index < width; index++) {
                    value += headWeight[out * width + index] * normalized[index];
                }
                output[rowIndex][out] = value;
            }
        }
        return output;
    }

    private double[][] gruLayer(double[][] sequence, int layerIndex, boolean reverse) {
        String suffix = reverse ? "_reverse" : "";
        int inputWidth = sequence[0].length;
        int gateWidth = hiddenSize * 3;
        String prefix = "encoder.";
        double[] weightInput = state.get(prefix + "weight_ih_l" + layerIndex + suffix);
        double[] weightHidden = state.get(prefix + "weight_hh_l" + layerIndex + suffix);
        double[] biasInput = state.get(prefix + "bias_ih_l" + layerIndex + suffix);
        double[] biasHidden = state.get(prefix + "bias_hh_l" + layerIndex + suffix);
        double[][] output = new double[sequence.length][hiddenSize];
        double[] hidden = new double[hiddenSize];
        for (int step = 0; step < sequence.length; step++) {
            int index = reverse ? sequence.length - 1 - step : step;
            double[] inputGates = project(sequence[index], weightInput, biasInput, gateWidth, inputWidth);
            double[] hiddenGates = project(hidden, weightHidden, biasHidden, gateWidth, hiddenSize);
            double[] next = new double[hiddenSize];
            for (int unit = 0; unit < hiddenSize; unit++) {
                double reset = sigmoid(inputGates[unit] + hiddenGates[unit]);
                double update = sigmoid(inputGates[hiddenSize + unit] + hiddenGates[hiddenSize + unit]);
                double candidate = Math.tanh(inputGates[hiddenSize * 2 + unit]
                        + reset * hiddenGates[hiddenSize * 2 + unit]);
                next[unit] = (1 - update) * candidate + update * hidden[unit];
            }
            hidden = next;
            output[index] = next;
        }
        return output;
    }

    private double[] project(double[] input, double[] weights, double[] bias, int rows, int columns) {
        double[] output = new double[rows];
        for (int row = 0; row < rows; row++) {
            double value = bias[row];
            int offset = row * columns;
            for (int column = 0; column < columns; column++) {
                value += weights[offset + column] * input[column];
            }
            output[row] = value;
        }
        return output;
    }

    private double sigmoid(double value) {
        if (value >= 0) {
            return 1 / (1 + Math.exp(-value));
        }
        double exp = Math.exp(value);
        return exp / (1 + exp);
    }

    private Xy toLocal(Xy point, Xy anchor) {
        double deltaLongitude = ((point.x() - anchor.x() + 540) % 360) - 180;
        double x = EARTH_RADIUS_M * deltaLongitude * Math.PI / 180 * Math.cos(anchor.y() * Math.PI / 180);
        double y = EARTH_RADIUS_M * (point.y() - anchor.y()) * Math.PI / 180;
        return new Xy(x, y);
    }

    private Xy toWgs84(double x, double y, Xy anchor) {
        double latitude = anchor.y() + y / EARTH_RADIUS_M * 180 / Math.PI;
        double longitude = anchor.x() + x / (EARTH_RADIUS_M * Math.cos(anchor.y() * Math.PI / 180)) * 180 / Math.PI;
        return new Xy(((longitude + 540) % 360 + 360) % 360 - 180, latitude);
    }

    private double round7(Double value) {
        if (value == null) {
            return Double.NaN;
        }
        return Math.round(value * 1e7) / 1e7;
    }
}
