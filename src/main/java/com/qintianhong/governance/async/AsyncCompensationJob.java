package com.qintianhong.governance.async;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import com.qintianhong.governance.GovernanceProperties;

/**
 * 补偿扫描 Job：按固定间隔捞取到期的失败任务并重新执行。
 *
 * <p>如果没有开启 Spring 的 @EnableScheduling，可以直接调用 {@link #compensate()}
 * 把它挂到 XXL-JOB、Elastic-Job 等外部调度上。</p>
 */
public class AsyncCompensationJob {

    private static final Logger log = LoggerFactory.getLogger(AsyncCompensationJob.class);

    private final AsyncTaskStore store;

    private final GovernanceAsyncTemplate template;

    private final GovernanceProperties properties;

    public AsyncCompensationJob(AsyncTaskStore store, GovernanceAsyncTemplate template,
                                GovernanceProperties properties) {
        this.store = store;
        this.template = template;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${governance.async.compensation-interval-ms:60000}")
    public void compensate() {
        if (!properties.getAsync().isCompensationEnabled()) {
            return;
        }
        List<String> dueTaskIds = store.pollDue(System.currentTimeMillis(),
                properties.getAsync().getCompensationBatch());
        if (dueTaskIds == null || dueTaskIds.isEmpty()) {
            return;
        }
        log.info("补偿扫描取到 {} 个到期任务", dueTaskIds.size());
        for (String taskId : dueTaskIds) {
            try {
                template.retry(taskId);
            } catch (Exception ex) {
                log.error("补偿任务重新入队失败 taskId={}", taskId, ex);
            }
        }
    }
}
