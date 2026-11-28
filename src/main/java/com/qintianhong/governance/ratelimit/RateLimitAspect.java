package com.qintianhong.governance.ratelimit;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.UUID;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.ParserContext;
import org.springframework.expression.common.TemplateParserContext;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.util.StringUtils;

import com.qintianhong.governance.GovernanceProperties;
import com.qintianhong.governance.util.DigestUtils;

/**
 * 滑动窗口限流切面。
 *
 * <p>ZSET 的 score 用毫秒时间戳：每次请求先 ZREMRANGEBYSCORE 清掉窗口外的成员，
 * 再 ZCARD 统计窗口内请求数。相比固定窗口，它不会在窗口边界出现两倍突发。</p>
 */
@Aspect
public class RateLimitAspect {

    private static final Logger log = LoggerFactory.getLogger(RateLimitAspect.class);

    private static final RedisScript<Long> SLIDING_WINDOW = new DefaultRedisScript<>(
            "local key = KEYS[1] "
                    + "local now = tonumber(ARGV[1]) "
                    + "local window = tonumber(ARGV[2]) "
                    + "local limit = tonumber(ARGV[3]) "
                    + "local member = ARGV[4] "
                    + "redis.call('ZREMRANGEBYSCORE', key, 0, now - window) "
                    + "local count = redis.call('ZCARD', key) "
                    + "if count < limit then "
                    + "  redis.call('ZADD', key, now, member) "
                    + "  redis.call('PEXPIRE', key, window) "
                    + "  return 1 "
                    + "end "
                    + "return 0",
            Long.class);

    private final StringRedisTemplate redis;

    private final GovernanceProperties properties;

    private final ExpressionParser parser = new SpelExpressionParser();

    private final ParserContext templateParserContext = new TemplateParserContext();

    private final ParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();

    public RateLimitAspect(StringRedisTemplate redis, GovernanceProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String key = resolveKey(joinPoint, method, rateLimit);
        long windowMillis = rateLimit.window() * 1000L;
        String member = System.currentTimeMillis() + "-" + UUID.randomUUID();
        Long allowed = redis.execute(SLIDING_WINDOW, Collections.singletonList(key),
                String.valueOf(System.currentTimeMillis()),
                String.valueOf(windowMillis),
                String.valueOf(rateLimit.permits()),
                member);
        if (allowed == null || allowed <= 0) {
            log.warn("触发限流 key={} permits={} window={}s", key, rateLimit.permits(), rateLimit.window());
            throw new RateLimitException(rateLimit.message());
        }
        return joinPoint.proceed();
    }

    private String resolveKey(ProceedingJoinPoint joinPoint, Method method, RateLimit rateLimit) {
        String prefix = properties.getRateLimit().getKeyPrefix();
        if (StringUtils.hasText(rateLimit.key())) {
            String expression = rateLimit.key().trim();
            if (!expression.startsWith("#")) {
                expression = "#" + expression;
            }
            Object value = parser.parseExpression(expression, templateParserContext)
                    .getValue(new MethodBasedEvaluationContext(null, method, joinPoint.getArgs(), nameDiscoverer));
            if (value == null) {
                throw new IllegalStateException("限流 key 表达式求值为空: " + rateLimit.key());
            }
            return prefix + method.getName() + ":" + value;
        }
        return prefix + method.getDeclaringClass().getSimpleName() + ":"
                + method.getName() + ":" + DigestUtils.argsDigest(joinPoint.getArgs());
    }
}
