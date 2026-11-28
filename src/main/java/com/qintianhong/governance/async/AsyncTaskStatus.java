package com.qintianhong.governance.async;

/**
 * 异步任务状态机。
 *
 * <pre>
 * PENDING ──► RUNNING ──► SUCCESS
 *                │
 *                └──► FAILED ──(未超过 maxRetry)──► 重新入队
 *                          └──(重试耗尽)──► COMPENSATING ──► COMPENSATED
 * </pre>
 */
public enum AsyncTaskStatus {

    /** 已受理，等待异步执行。 */
    PENDING,

    /** 正在执行。 */
    RUNNING,

    /** 执行成功。 */
    SUCCESS,

    /** 执行失败，等待重试。 */
    FAILED,

    /** 重试耗尽，正在执行补偿。 */
    COMPENSATING,

    /** 补偿完成。 */
    COMPENSATED
}
