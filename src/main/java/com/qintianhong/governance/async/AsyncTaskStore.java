package com.qintianhong.governance.async;

import java.util.List;

/**
 * 异步任务存储抽象。默认实现是 Redis，方便替换成数据库表或 MQ 元数据。
 */
public interface AsyncTaskStore {

    /**
     * 写入任务记录；key 已存在时返回 false（用于任务级幂等）。
     */
    boolean saveIfAbsent(AsyncTaskRecord record);

    void save(AsyncTaskRecord record);

    AsyncTaskRecord load(String taskId);

    /**
     * 把任务放进延迟队列，在指定时间点之后可被补偿扫描拾取。
     */
    void scheduleRetry(String taskId, long epochMillis);

    void cancelRetry(String taskId);

    /**
     * 取出到期任务并从延迟队列移除，交给补偿逻辑执行。
     */
    List<String> pollDue(long nowEpochMillis, int limit);
}
