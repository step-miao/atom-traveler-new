package com.atomtraveler.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    /** 高德 Web 服务 Key，未配置时路线/逆地理编码接口返回明确错误。 */
    private String amapKey = "";

    /** 系统默认开放状态，数据库/Redis 中没有配置时使用。 */
    private boolean systemDefaultOpen = true;

    private SiliconFlow siliconflow = new SiliconFlow();

    private Cors cors = new Cors();

    public static class SiliconFlow {
        private String apiKey = "";
        private String baseUrl = "https://api.siliconflow.cn/v1";
        private String model = "deepseek-ai/DeepSeek-V3";

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }
    }

    public static class Cors {
        private String allowedOrigins = "http://localhost:5173,http://127.0.0.1:5173";

        public String getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(String allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }

    public String getAmapKey() {
        return amapKey;
    }

    public void setAmapKey(String amapKey) {
        this.amapKey = amapKey;
    }

    public boolean isSystemDefaultOpen() {
        return systemDefaultOpen;
    }

    public void setSystemDefaultOpen(boolean systemDefaultOpen) {
        this.systemDefaultOpen = systemDefaultOpen;
    }

    public SiliconFlow getSiliconflow() {
        return siliconflow;
    }

    public void setSiliconflow(SiliconFlow siliconflow) {
        this.siliconflow = siliconflow;
    }

    public Cors getCors() {
        return cors;
    }

    public void setCors(Cors cors) {
        this.cors = cors;
    }
}
