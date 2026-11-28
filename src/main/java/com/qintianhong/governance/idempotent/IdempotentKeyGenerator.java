package com.qintianhong.governance.idempotent;

import java.lang.reflect.Method;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.ParserContext;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.util.StringUtils;

import com.qintianhong.governance.GovernanceProperties;
import com.qintianhong.governance.util.DigestUtils;

/**
 * 幂等 key 生成：支持 SpEL 表达式，未配置表达式时退化为「类名:方法名:参数摘要」。
 */
public class IdempotentKeyGenerator {

    private static final ParserContext TEMPLATE = new org.springframework.expression.common.TemplateParserContext();

    private final ExpressionParser parser = new SpelExpressionParser();

    private final ParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();

    private final GovernanceProperties properties;

    public IdempotentKeyGenerator(GovernanceProperties properties) {
        this.properties = properties;
    }

    public String generate(ProceedingJoinPoint joinPoint, Idempotent idempotent) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String prefix = StringUtils.hasText(idempotent.prefix())
                ? idempotent.prefix()
                : properties.getIdempotent().getKeyPrefix();
        if (StringUtils.hasText(idempotent.key())) {
            String expression = idempotent.key().trim();
            if (!expression.startsWith("#")) {
                expression = "#" + expression;
            }
            Object value = parser.parseExpression(expression, TEMPLATE)
                    .getValue(new MethodBasedEvaluationContext(null, method, joinPoint.getArgs(), nameDiscoverer));
            if (value == null) {
                throw new IllegalStateException("幂等 key 表达式求值为空: " + idempotent.key());
            }
            return prefix + value;
        }
        return prefix + method.getDeclaringClass().getSimpleName()
                + ":" + method.getName()
                + ":" + DigestUtils.argsDigest(joinPoint.getArgs());
    }
}
