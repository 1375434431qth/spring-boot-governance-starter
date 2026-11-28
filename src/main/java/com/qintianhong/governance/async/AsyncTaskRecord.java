package com.qintianhong.governance.async;

/**
 * 异步任务记录。以 JSON 形式存在 Redis，既做幂等标记，也做重试与补偿的依据。
 */
public class AsyncTaskRecord {

    private String taskId;

    private String scene;

    private String payloadJson;

    private AsyncTaskStatus status;

    private int retryCount;

    private String error;

    private long createTime;

    private long updateTime;

    public static AsyncTaskRecord pending(String taskId, String scene, String payloadJson) {
        long now = System.currentTimeMillis();
        AsyncTaskRecord record = new AsyncTaskRecord();
        record.taskId = taskId;
        record.scene = scene;
        record.payloadJson = payloadJson;
        record.status = AsyncTaskStatus.PENDING;
        record.retryCount = 0;
        record.createTime = now;
        record.updateTime = now;
        return record;
    }

    public void touch() {
        this.updateTime = System.currentTimeMillis();
    }

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public String getScene() {
        return scene;
    }

    public void setScene(String scene) {
        this.scene = scene;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public void setPayloadJson(String payloadJson) {
        this.payloadJson = payloadJson;
    }

    public AsyncTaskStatus getStatus() {
        return status;
    }

    public void setStatus(AsyncTaskStatus status) {
        this.status = status;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(int retryCount) {
        this.retryCount = retryCount;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public long getCreateTime() {
        return createTime;
    }

    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }

    public long getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(long updateTime) {
        this.updateTime = updateTime;
    }

    @Override
    public String toString() {
        return "AsyncTaskRecord{taskId='" + taskId + "', scene='" + scene + "', status=" + status
                + ", retryCount=" + retryCount + ", error='" + error + "'}";
    }
}
