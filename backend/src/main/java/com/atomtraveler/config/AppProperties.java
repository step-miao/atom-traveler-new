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

    private Cache cache = new Cache();

    private Security security = new Security();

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

    public static class Cache {
        /** 单条缓存 JSON 的最大字节数，超限结果正常返回但不写入缓存。 */
        private int maxValueBytes = 262144;

        /** 并发回源锁默认 TTL（秒）。 */
        private long lockTtlSeconds = 20;

        /** 未获得锁时最多等待毫秒数。 */
        private long lockWaitMaxMillis = 2000;

        /** 等待期间重查间隔的最小/最大毫秒数与最多重查次数。 */
        private long lockWaitMinIntervalMillis = 200;
        private long lockWaitMaxIntervalMillis = 300;
        private int lockWaitMaxAttempts = 8;

        public int getMaxValueBytes() {
            return maxValueBytes;
        }

        public void setMaxValueBytes(int maxValueBytes) {
            this.maxValueBytes = maxValueBytes;
        }

        public long getLockTtlSeconds() {
            return lockTtlSeconds;
        }

        public void setLockTtlSeconds(long lockTtlSeconds) {
            this.lockTtlSeconds = lockTtlSeconds;
        }

        public long getLockWaitMaxMillis() {
            return lockWaitMaxMillis;
        }

        public void setLockWaitMaxMillis(long lockWaitMaxMillis) {
            this.lockWaitMaxMillis = lockWaitMaxMillis;
        }

        public long getLockWaitMinIntervalMillis() {
            return lockWaitMinIntervalMillis;
        }

        public void setLockWaitMinIntervalMillis(long lockWaitMinIntervalMillis) {
            this.lockWaitMinIntervalMillis = lockWaitMinIntervalMillis;
        }

        public long getLockWaitMaxIntervalMillis() {
            return lockWaitMaxIntervalMillis;
        }

        public void setLockWaitMaxIntervalMillis(long lockWaitMaxIntervalMillis) {
            this.lockWaitMaxIntervalMillis = lockWaitMaxIntervalMillis;
        }

        public int getLockWaitMaxAttempts() {
            return lockWaitMaxAttempts;
        }

        public void setLockWaitMaxAttempts(int lockWaitMaxAttempts) {
            this.lockWaitMaxAttempts = lockWaitMaxAttempts;
        }
    }

    public static class Security {
        /** HMAC-SHA256 签发 Token 的密钥；未配置时启动随机生成（重启后旧 Token 失效）。 */
        private String tokenSecret = "";

        /** Token 与 Redis 会话有效期（小时）。 */
        private int tokenTtlHours = 12;

        /** 生产 HTTPS 环境建议设为 true；本地 HTTP 开发保持 false。 */
        private boolean cookieSecure = false;

        private String cookieSameSite = "Lax";

        public String getTokenSecret() {
            return tokenSecret;
        }

        public void setTokenSecret(String tokenSecret) {
            this.tokenSecret = tokenSecret;
        }

        public int getTokenTtlHours() {
            return tokenTtlHours;
        }

        public void setTokenTtlHours(int tokenTtlHours) {
            this.tokenTtlHours = tokenTtlHours;
        }

        public boolean isCookieSecure() {
            return cookieSecure;
        }

        public void setCookieSecure(boolean cookieSecure) {
            this.cookieSecure = cookieSecure;
        }

        public String getCookieSameSite() {
            return cookieSameSite;
        }

        public void setCookieSameSite(String cookieSameSite) {
            this.cookieSameSite = cookieSameSite;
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

    public Cache getCache() {
        return cache;
    }

    public void setCache(Cache cache) {
        this.cache = cache;
    }

    public Security getSecurity() {
        return security;
    }

    public void setSecurity(Security security) {
        this.security = security;
    }
}
