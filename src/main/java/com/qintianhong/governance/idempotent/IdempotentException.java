package com.qintianhong.governance.idempotent;

/**
 * 重复提交时抛出。业务侧通常由全局异常处理器统一转成 HTTP 429 / 业务错误码。
 */
public class IdempotentException extends RuntimeException {

    public IdempotentException(String message) {
        super(message);
    }
}
