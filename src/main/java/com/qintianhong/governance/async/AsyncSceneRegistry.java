package com.qintianhong.governance.async;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 场景与处理器的映射。补偿扫描依赖它把 Redis 里的任务还原回可执行对象，
 * 因此应用启动时需要把处理器注册进来（首次 submit 会自动注册）。
 */
public class AsyncSceneRegistry {

    private final Map<String, AsyncStageHandler<?>> handlers = new ConcurrentHashMap<>();

    public void register(String scene, AsyncStageHandler<?> handler) {
        if (scene == null || handler == null) {
            return;
        }
        handlers.put(scene, handler);
    }

    @SuppressWarnings("unchecked")
    public <T> AsyncStageHandler<T> get(String scene) {
        return (AsyncStageHandler<T>) handlers.get(scene);
    }

    public boolean contains(String scene) {
        return handlers.containsKey(scene);
    }
}
