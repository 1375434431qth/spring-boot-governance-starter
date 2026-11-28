package com.qintianhong.governance.async;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;

import com.qintianhong.governance.GovernanceProperties;
import com.qintianhong.governance.util.DigestUtils;
import com.qintianhong.governance.util.JsonCodec;

/**
 * 「两步式 + 临时任务异步化」编排器。
 *
 * <p>设计目标是把长事务从主链路里摘出去，同时保证三件事：</p>
 * <ol>
 *   <li><b>任务级幂等</b>：taskId 由「场景 + 载荷摘要」生成，同一载荷重复提交只会被执行一次。</li>
 *   <li><b>状态可查</b>：每次状态流转都写回 Redis，接口侧可以按 taskId 轮询结果。</li>
 *   <li><b>失败可补偿</b>：失败任务按退避策略重新入队，重试耗尽后调用 compensate 兜底。</li>
 * </ol>
 */
public class GovernanceAsyncTemplate {

    private static final Logger log = LoggerFactory.getLogger(GovernanceAsyncTemplate.class);

    private final AsyncTaskStore store;

    private final AsyncSceneRegistry registry;

    private final TaskExecutor executor;

    private final GovernanceProperties properties;

    public GovernanceAsyncTemplate(AsyncTaskStore store, AsyncSceneRegistry registry,
                                   TaskExecutor executor, GovernanceProperties properties) {
        this.store = store;
        this.registry = registry;
        this.executor = executor;
        this.properties = properties;
    }

    /**
     * 使用已注册的处理器提交任务。
     */
    public <T> String submit(String scene, T payload) {
        AsyncStageHandler<T> handler = registry.get(scene);
        if (handler == null) {
            throw new IllegalStateException("异步场景未注册处理器: " + scene);
        }
        return submit(scene, payload, handler);
    }

    /**
     * 提交任务并注册处理器。
     *
     * @return taskId，可用于查询状态；重复提交同一载荷返回同一个 taskId
     */
    public <T> String submit(String scene, T payload, AsyncStageHandler<T> handler) {
        registry.register(scene, handler);
        String taskId = buildTaskId(scene, payload);
        AsyncTaskRecord record = AsyncTaskRecord.pending(taskId, scene, JsonCodec.toJson(payload));
        if (!store.saveIfAbsent(record)) {
            log.info("异步任务已存在，幂等返回 taskId={}", taskId);
            return taskId;
        }
        try {
            handler.prepare(payload);
        } catch (RuntimeException ex) {
            record.setStatus(AsyncTaskStatus.FAILED);
            record.setError("prepare 阶段失败: " + ex.getMessage());
            record.touch();
            store.save(record);
            log.error("异步任务 prepare 阶段失败 taskId={}", taskId, ex);
            throw ex;
        }
        executor.execute(() -> runTask(record, payload, handler));
        return taskId;
    }

    /**
     * 查询任务状态，任务不存在或已过期时返回 null。
     */
    public AsyncTaskRecord query(String taskId) {
        return store.load(taskId);
    }

    /**
     * 补偿入口：由补偿 Job 或 XXL-JOB 这类外部调度调用。
     */
    public void retry(String taskId) {
        AsyncTaskRecord record = store.load(taskId);
        if (record == null) {
            log.warn("重试任务不存在或已过期 taskId={}", taskId);
            return;
        }
        AsyncStageHandler<Object> handler = registry.get(record.getScene());
        if (handler == null) {
            log.warn("重试失败：场景未注册处理器 scene={} taskId={}", record.getScene(), taskId);
            return;
        }
        Object payload = JsonCodec.fromJson(record.getPayloadJson(), handler.payloadType());
        executor.execute(() -> runTask(record, payload, handler));
    }

    private <T> void runTask(AsyncTaskRecord record, T payload, AsyncStageHandler<T> handler) {
        record.setStatus(AsyncTaskStatus.RUNNING);
        record.touch();
        store.save(record);
        try {
            handler.process(payload);
            record.setStatus(AsyncTaskStatus.SUCCESS);
            record.setError(null);
            record.touch();
            store.save(record);
            store.cancelRetry(record.getTaskId());
            log.info("异步任务执行成功 taskId={} scene={}", record.getTaskId(), record.getScene());
        } catch (Exception ex) {
            int retryCount = record.getRetryCount() + 1;
            record.setRetryCount(retryCount);
            record.setError(ex.getClass().getSimpleName() + ": " + ex.getMessage());
            record.touch();
            if (retryCount < properties.getAsync().getMaxRetry()) {
                record.setStatus(AsyncTaskStatus.FAILED);
                store.save(record);
                long delay = properties.getAsync().getRetryDelay().toMillis() * retryCount;
                store.scheduleRetry(record.getTaskId(), System.currentTimeMillis() + delay);
                log.warn("异步任务失败，{}ms 后第 {} 次重试 taskId={}", delay, retryCount, record.getTaskId(), ex);
            } else {
                record.setStatus(AsyncTaskStatus.COMPENSATING);
                store.save(record);
                log.error("异步任务重试耗尽，进入补偿 taskId={}", record.getTaskId(), ex);
                safeCompensate(record, payload, handler);
            }
        }
    }

    private <T> void safeCompensate(AsyncTaskRecord record, T payload, AsyncStageHandler<T> handler) {
        try {
            handler.compensate(payload);
            record.setStatus(AsyncTaskStatus.COMPENSATED);
            record.touch();
            store.save(record);
            log.info("异步任务补偿完成 taskId={}", record.getTaskId());
        } catch (Exception ex) {
            record.setStatus(AsyncTaskStatus.FAILED);
            record.setError("补偿失败: " + ex.getMessage());
            record.touch();
            store.save(record);
            log.error("异步任务补偿失败 taskId={}", record.getTaskId(), ex);
        }
    }

    private String buildTaskId(String scene, Object payload) {
        return scene + ":" + DigestUtils.md5(JsonCodec.toJson(payload));
    }
}
