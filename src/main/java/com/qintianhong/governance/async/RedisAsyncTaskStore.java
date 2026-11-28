package com.qintianhong.governance.async;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.data.redis.core.StringRedisTemplate;

import com.qintianhong.governance.GovernanceProperties;
import com.qintianhong.governance.util.JsonCodec;

/**
 * Redis 实现：
 * <ul>
 *   <li>任务体：{@code gv:async:task:{taskId}}，JSON，带 TTL。</li>
 *   <li>延迟队列：{@code gv:async:retry}，ZSET，score 为下次可执行的毫秒时间戳。</li>
 * </ul>
 */
public class RedisAsyncTaskStore implements AsyncTaskStore {

    private final StringRedisTemplate redis;

    private final GovernanceProperties properties;

    public RedisAsyncTaskStore(StringRedisTemplate redis, GovernanceProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    private String taskKey(String taskId) {
        return properties.getAsync().getKeyPrefix() + "task:" + taskId;
    }

    private String retryKey() {
        return properties.getAsync().getKeyPrefix() + "retry";
    }

    @Override
    public boolean saveIfAbsent(AsyncTaskRecord record) {
        Boolean ok = redis.opsForValue().setIfAbsent(taskKey(record.getTaskId()),
                JsonCodec.toJson(record), properties.getAsync().getRecordTtl());
        return Boolean.TRUE.equals(ok);
    }

    @Override
    public void save(AsyncTaskRecord record) {
        redis.opsForValue().set(taskKey(record.getTaskId()),
                JsonCodec.toJson(record), properties.getAsync().getRecordTtl());
    }

    @Override
    public AsyncTaskRecord load(String taskId) {
        String json = redis.opsForValue().get(taskKey(taskId));
        return json == null ? null : JsonCodec.fromJson(json, AsyncTaskRecord.class);
    }

    @Override
    public void scheduleRetry(String taskId, long epochMillis) {
        redis.opsForZSet().add(retryKey(), taskId, epochMillis);
    }

    @Override
    public void cancelRetry(String taskId) {
        redis.opsForZSet().remove(retryKey(), taskId);
    }

    @Override
    public List<String> pollDue(long nowEpochMillis, int limit) {
        Set<String> ids = redis.opsForZSet().rangeByScore(retryKey(), 0, nowEpochMillis, 0, limit);
        if (ids == null || ids.isEmpty()) {
            return new ArrayList<>();
        }
        redis.opsForZSet().remove(retryKey(), ids.toArray());
        return new ArrayList<>(ids);
    }
}
