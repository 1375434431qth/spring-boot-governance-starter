package com.qintianhong.governance.idempotent;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * 接口幂等注解。方法执行前先在 Redis 上抢占 key，抢占失败即视为重复提交。
 *
 * <pre>{@code
 * // 默认 key：类名 + 方法名 + 参数摘要
 * @Idempotent
 * public void submit(Long orderId) { ... }
 *
 * // 自定义 key：SpEL 表达式，支持 #参数名 / #p0 / #root
 * @Idempotent(key = "#orderId", expire = 300, unit = TimeUnit.SECONDS)
 * public void submit(Long orderId) { ... }
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {

    /**
     * 业务 key 表达式（SpEL）。为空时使用「类名:方法名:参数摘要」。
     */
    String key() default "";

    /**
     * key 前缀，为空时取 {@code governance.idempotent.key-prefix}。
     */
    String prefix() default "";

    /**
     * 有效期，小于 0 时取 {@code governance.idempotent.default-ttl}。
     */
    long expire() default -1;

    /**
     * 有效期单位。
     */
    TimeUnit unit() default TimeUnit.SECONDS;

    /**
     * 命中重复提交时抛出的异常信息。
     */
    String message() default "请求正在处理或已处理，请勿重复提交";
}
