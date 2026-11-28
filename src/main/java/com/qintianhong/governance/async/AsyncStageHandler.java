package com.qintianhong.governance.async;

/**
 * 异步场景处理器：一个场景 = 一步同步动作 + 一步异步动作 + 一步补偿动作。
 *
 * <pre>{@code
 * @Component
 * public class OrderNotifyHandler implements AsyncStageHandler<OrderEvent> {
 *
 *     @Override
 *     public Class<OrderEvent> payloadType() {
 *         return OrderEvent.class;
 *     }
 *
 *     @Override
 *     public void prepare(OrderEvent payload) {
 *         // 第一步：同步阶段，通常写主表 / 落临时任务表，事务内完成
 *     }
 *
 *     @Override
 *     public void process(OrderEvent payload) throws Exception {
 *         // 第二步：异步阶段，调用外部服务 / 发消息 / 跑重活
 *     }
 *
 *     @Override
 *     public void compensate(OrderEvent payload) {
 *         // 重试耗尽后的兜底，比如回滚积分、告警
 *     }
 * }
 * }</pre>
 *
 * @param <T> 任务载荷类型
 */
public interface AsyncStageHandler<T> {

    /**
     * 载荷类型，供补偿阶段反序列化 Redis 中的 JSON。
     */
    Class<T> payloadType();

    /**
     * 第一步（同步）：落库、校验、占用资源。抛异常则任务直接失败，不会进入异步阶段。
     */
    default void prepare(T payload) {
    }

    /**
     * 第二步（异步）：真正的耗时动作，抛异常触发重试。
     */
    void process(T payload) throws Exception;

    /**
     * 补偿：重试耗尽后执行，默认空实现。
     */
    default void compensate(T payload) {
    }
}
