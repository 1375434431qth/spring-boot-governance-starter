package com.qintianhong.governance;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.qintianhong.governance.async.AsyncCompensationJob;
import com.qintianhong.governance.async.AsyncSceneRegistry;
import com.qintianhong.governance.async.AsyncTaskStore;
import com.qintianhong.governance.async.GovernanceAsyncTemplate;
import com.qintianhong.governance.async.RedisAsyncTaskStore;
import com.qintianhong.governance.idempotent.IdempotentAspect;
import com.qintianhong.governance.idempotent.IdempotentKeyGenerator;
import com.qintianhong.governance.ratelimit.RateLimitAspect;

/**
 * 自动装配入口。引入 starter 后无需任何额外配置即可获得三个切面与异步编排能力。
 */
@AutoConfiguration
@EnableScheduling
@EnableConfigurationProperties(GovernanceProperties.class)
public class GovernanceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public IdempotentKeyGenerator idempotentKeyGenerator(GovernanceProperties properties) {
        return new IdempotentKeyGenerator(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public IdempotentAspect idempotentAspect(StringRedisTemplate redisTemplate,
                                            GovernanceProperties properties,
                                            IdempotentKeyGenerator keyGenerator) {
        return new IdempotentAspect(redisTemplate, properties, keyGenerator);
    }

    @Bean
    @ConditionalOnMissingBean
    public RateLimitAspect rateLimitAspect(StringRedisTemplate redisTemplate,
                                           GovernanceProperties properties) {
        return new RateLimitAspect(redisTemplate, properties);
    }

    @Bean(name = "governanceAsyncExecutor")
    @ConditionalOnMissingBean(name = "governanceAsyncExecutor")
    public ThreadPoolTaskExecutor governanceAsyncExecutor(GovernanceProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(properties.getAsync().getCorePoolSize());
        executor.setMaxPoolSize(properties.getAsync().getMaxPoolSize());
        executor.setQueueCapacity(properties.getAsync().getQueueCapacity());
        executor.setThreadNamePrefix("governance-async-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }

    @Bean
    @ConditionalOnMissingBean
    public AsyncTaskStore asyncTaskStore(StringRedisTemplate redisTemplate,
                                         GovernanceProperties properties) {
        return new RedisAsyncTaskStore(redisTemplate, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public AsyncSceneRegistry asyncSceneRegistry() {
        return new AsyncSceneRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public GovernanceAsyncTemplate governanceAsyncTemplate(AsyncTaskStore asyncTaskStore,
                                                          AsyncSceneRegistry asyncSceneRegistry,
                                                          ThreadPoolTaskExecutor governanceAsyncExecutor,
                                                          GovernanceProperties properties) {
        return new GovernanceAsyncTemplate(asyncTaskStore, asyncSceneRegistry,
                governanceAsyncExecutor, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "governance.async", name = "compensation-enabled",
            havingValue = "true", matchIfMissing = true)
    public AsyncCompensationJob asyncCompensationJob(AsyncTaskStore asyncTaskStore,
                                                     GovernanceAsyncTemplate governanceAsyncTemplate,
                                                     GovernanceProperties properties) {
        return new AsyncCompensationJob(asyncTaskStore, governanceAsyncTemplate, properties);
    }
}
