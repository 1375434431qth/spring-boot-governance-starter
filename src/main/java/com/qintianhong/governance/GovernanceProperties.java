package com.qintianhong.governance;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 全局配置项。所有 key 统一加前缀，方便与业务 Redis 数据隔离。
 *
 * <pre>
 * governance:
 *   idempotent:
 *     key-prefix: gv:idem:
 *     default-ttl: 60s
 *     release-on-exception: true
 *   rate-limit:
 *     key-prefix: gv:rate:
 *   async:
 *     key-prefix: gv:async:
 *     core-pool-size: 4
 *     max-pool-size: 16
 *     queue-capacity: 500
 *     max-retry: 3
 *     retry-delay: 30s
 *     record-ttl: 24h
 *     compensation-batch: 50
 *     compensation-interval-ms: 60000
 * </pre>
 */
@ConfigurationProperties(prefix = "governance")
public class GovernanceProperties {

    private final Idempotent idempotent = new Idempotent();

    private final RateLimit rateLimit = new RateLimit();

    private final Async async = new Async();

    public Idempotent getIdempotent() {
        return idempotent;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public Async getAsync() {
        return async;
    }

    public static class Idempotent {

        /** 幂等 key 前缀。 */
        private String keyPrefix = "gv:idem:";

        /** 未在注解上指定 expire 时使用的默认有效期。 */
        private Duration defaultTtl = Duration.ofSeconds(60);

        /** 业务抛异常时是否释放 key（true 表示允许用户重试）。 */
        private boolean releaseOnException = true;

        public String getKeyPrefix() {
            return keyPrefix;
        }

        public void setKeyPrefix(String keyPrefix) {
            this.keyPrefix = keyPrefix;
        }

        public Duration getDefaultTtl() {
            return defaultTtl;
        }

        public void setDefaultTtl(Duration defaultTtl) {
            this.defaultTtl = defaultTtl;
        }

        public boolean isReleaseOnException() {
            return releaseOnException;
        }

        public void setReleaseOnException(boolean releaseOnException) {
            this.releaseOnException = releaseOnException;
        }
    }

    public static class RateLimit {

        /** 限流 key 前缀。 */
        private String keyPrefix = "gv:rate:";

        public String getKeyPrefix() {
            return keyPrefix;
        }

        public void setKeyPrefix(String keyPrefix) {
            this.keyPrefix = keyPrefix;
        }
    }

    public static class Async {

        /** 异步任务 key 前缀。 */
        private String keyPrefix = "gv:async:";

        /** 异步执行线程池核心线程数。 */
        private int corePoolSize = 4;

        /** 异步执行线程池最大线程数。 */
        private int maxPoolSize = 16;

        /** 异步执行线程池队列容量。 */
        private int queueCapacity = 500;

        /** 最大重试次数（不含首次执行）。 */
        private int maxRetry = 3;

        /** 重试基础退避时间，第 n 次重试等待 n * retryDelay。 */
        private Duration retryDelay = Duration.ofSeconds(30);

        /** 任务记录的保留时长。 */
        private Duration recordTtl = Duration.ofHours(24);

        /** 每轮补偿扫描的最大任务数。 */
        private int compensationBatch = 50;

        /** 补偿扫描间隔（毫秒）。 */
        private long compensationIntervalMs = 60_000L;

        /** 是否开启自动补偿扫描。 */
        private boolean compensationEnabled = true;

        public String getKeyPrefix() {
            return keyPrefix;
        }

        public void setKeyPrefix(String keyPrefix) {
            this.keyPrefix = keyPrefix;
        }

        public int getCorePoolSize() {
            return corePoolSize;
        }

        public void setCorePoolSize(int corePoolSize) {
            this.corePoolSize = corePoolSize;
        }

        public int getMaxPoolSize() {
            return maxPoolSize;
        }

        public void setMaxPoolSize(int maxPoolSize) {
            this.maxPoolSize = maxPoolSize;
        }

        public int getQueueCapacity() {
            return queueCapacity;
        }

        public void setQueueCapacity(int queueCapacity) {
            this.queueCapacity = queueCapacity;
        }

        public int getMaxRetry() {
            return maxRetry;
        }

        public void setMaxRetry(int maxRetry) {
            this.maxRetry = maxRetry;
        }

        public Duration getRetryDelay() {
            return retryDelay;
        }

        public void setRetryDelay(Duration retryDelay) {
            this.retryDelay = retryDelay;
        }

        public Duration getRecordTtl() {
            return recordTtl;
        }

        public void setRecordTtl(Duration recordTtl) {
            this.recordTtl = recordTtl;
        }

        public int getCompensationBatch() {
            return compensationBatch;
        }

        public void setCompensationBatch(int compensationBatch) {
            this.compensationBatch = compensationBatch;
        }

        public long getCompensationIntervalMs() {
            return compensationIntervalMs;
        }

        public void setCompensationIntervalMs(long compensationIntervalMs) {
            this.compensationIntervalMs = compensationIntervalMs;
        }

        public boolean isCompensationEnabled() {
            return compensationEnabled;
        }

        public void setCompensationEnabled(boolean compensationEnabled) {
            this.compensationEnabled = compensationEnabled;
        }
    }
}
