package com.qintianhong.governance.ratelimit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 滑动窗口限流注解，基于 Redis ZSET 实现。
 *
 * <pre>{@code
 * // 单 IP 10 秒内最多 5 次
 * @RateLimit(key = "#ip", permits = 5, window = 10)
 * public Result list(String ip) { ... }
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimit {

    /**
     * 限流维度表达式（SpEL），如用户 id、IP、租户 id。为空时按「类名:方法名:参数摘要」聚合。
     */
    String key() default "";

    /**
     * 窗口内允许的最大请求数。
     */
    int permits() default 10;

    /**
     * 窗口长度，单位秒。
     */
    int window() default 60;

    /**
     * 触发限流时抛出的异常信息。
     */
    String message() default "请求过于频繁，请稍后再试";
}
