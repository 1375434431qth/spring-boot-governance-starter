package com.qintianhong.governance.idempotent;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import com.qintianhong.governance.GovernanceProperties;

/**
 * 幂等切面。核心是一段 Lua：key 不存在才写入，写入成功即抢到执行权。
 *
 * <p>用 Lua 而不是 setIfAbsent 的原因：EXISTS + SET 必须在同一个原子脚本里完成，
 * 否则两个并发请求可能都判断为「不存在」。</p>
 */
@Aspect
public class IdempotentAspect {

    private static final Logger log = LoggerFactory.getLogger(IdempotentAspect.class);

    private static final RedisScript<Long> ACQUIRE = new DefaultRedisScript<>(
            // key 已存在直接返回 0；不刷新 TTL，避免重复请求把锁续命成「永远占用」
            "if redis.call('exists', KEYS[1]) == 1 then "
                    + "  return 0 "
                    + "end "
                    + "redis.call('set', KEYS[1], ARGV[1], 'PX', ARGV[2]) "
                    + "return 1",
            Long.class);

    private final StringRedisTemplate redis;

    private final GovernanceProperties properties;

    private final IdempotentKeyGenerator keyGenerator;

    public IdempotentAspect(StringRedisTemplate redis, GovernanceProperties properties,
                            IdempotentKeyGenerator keyGenerator) {
        this.redis = redis;
        this.properties = properties;
        this.keyGenerator = keyGenerator;
    }

    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint joinPoint, Idempotent idempotent) throws Throwable {
        String key = keyGenerator.generate(joinPoint, idempotent);
        String token = UUID.randomUUID().toString().replace("-", "");
        Duration ttl = resolveTtl(idempotent);
        Long acquired = redis.execute(ACQUIRE, Collections.singletonList(key), token,
                String.valueOf(ttl.toMillis()));
        if (acquired == null || acquired <= 0) {
            log.warn("命中重复提交 key={}", key);
            throw new IdempotentException(idempotent.message());
        }
        try {
            return joinPoint.proceed();
        } catch (Throwable ex) {
            if (properties.getIdempotent().isReleaseOnException() && shouldRelease(ex)) {
                redis.delete(key);
            }
            throw ex;
        }
    }

    private Duration resolveTtl(Idempotent idempotent) {
        if (idempotent.expire() >= 0) {
            return Duration.ofMillis(idempotent.unit().toMillis(idempotent.expire()));
        }
        return properties.getIdempotent().getDefaultTtl();
    }

    /**
     * 只有业务异常才释放 key 允许重试；幂等冲突本身不再重复释放。
     */
    private boolean shouldRelease(Throwable ex) {
        return !(ex instanceof IdempotentException);
    }
}
