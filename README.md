# spring-boot-governance-starter

> 一个注解解决三件事：接口幂等、滑动窗口限流、长事务异步化 + 失败补偿。
> Java 17 / Spring Boot 3.x / Redis，零侵入、无额外依赖、引入即生效。

[![Java](https://img.shields.io/badge/Java-17-orange)](https://adoptium.net/)
[![Spring%20Boot](https://img.shields.io/badge/Spring%20Boot-3.2.x-green)](https://spring.io/projects/spring-boot)
[![License](https://img.shields.io/badge/License-MIT-blue)](LICENSE)

## 为什么会有这个项目

在做多身份、多状态、多角色的赛事平台时，下面这段代码几乎每个写接口都要抄一遍：

```java
String key = "order:" + orderNo;
if (!redis.setIfAbsent(key, "1", 60, TimeUnit.SECONDS)) {
    throw new BizException("请勿重复提交");
}
```

抄三遍之后就会发现：key 的拼法各写各的、过期时间藏在魔法数字里、限流又是一套 ZSET 脚本、长事务拆异步还得自己记账和兜底。
于是把这三块从业务代码里抽出来，做成一个**主代码约 1.1k 行、可读、可改**的 starter（21 个 Java 文件，含注释）。

## 特性一览

| 能力 | 注解 / API | 实现要点 |
| --- | --- | --- |
| 接口幂等 | `@Idempotent` | Lua 脚本内 `EXISTS` + `SET PX` 原子抢占，命中重复提交抛 `IdempotentException` |
| 滑动窗口限流 | `@RateLimit` | ZSET + Lua，`ZREMRANGEBYSCORE` → `ZCARD` → `ZADD`，无固定窗口的边界突发 |
| 两步式异步 | `asyncTemplate.submit(...)` | 同步阶段落库、异步阶段执行、失败按退避重试、耗尽后补偿 |
| 任务可查 | `asyncTemplate.query(taskId)` | 任务状态全量落 Redis，接口侧可轮询 |
| 自动补偿 | `AsyncCompensationJob` | Redis 延迟队列（ZSET）扫描，也可直接挂 XXL-JOB |

## 架构

```mermaid
flowchart LR
    subgraph 请求链路
        A[业务方法] --> B{@Idempotent}
        B -- 抢到 key --> C{@RateLimit}
        B -- key 已存在 --> X1[IdempotentException 429]
        C -- 窗口内 --> D[执行业务]
        C -- 超限 --> X2[RateLimitException 429]
    end

    subgraph 异步编排
        D --> E[prepare 同步阶段]
        E --> F[落 AsyncTaskRecord PENDING]
        F --> G[(Redis 任务表)]
        F --> H[线程池异步执行 process]
        H -- 成功 --> I[SUCCESS]
        H -- 失败 --> J[FAILED + 延迟队列 ZSET]
        J --> K[补偿 Job 扫描到期任务]
        K --> H
        J -- 重试耗尽 --> L[compensate 兜底]
    end
```

## 快速开始

### 1. 本地安装

```bash
git clone https://github.com/1375434431qth/spring-boot-governance-starter.git
cd spring-boot-governance-starter
mvn clean install
```

```xml
<dependency>
    <groupId>com.qintianhong</groupId>
    <artifactId>spring-boot-governance-starter</artifactId>
    <version>1.0.0</version>
</dependency>
```

### 2. 配置

```yaml
spring:
  data:
    redis:
      host: 127.0.0.1
      port: 6379

governance:
  idempotent:
    key-prefix: "gv:idem:"
    default-ttl: 60s
    release-on-exception: true   # 业务异常时释放 key，允许用户重试
  rate-limit:
    key-prefix: "gv:rate:"
  async:
    core-pool-size: 4
    max-pool-size: 16
    queue-capacity: 500
    max-retry: 3
    retry-delay: 30s             # 第 n 次重试等待 n * retry-delay
```

## 一、接口幂等

```java
@Idempotent(key = "#req.orderNo", expire = 120, unit = TimeUnit.SECONDS, message = "订单正在处理中")
@PostMapping("/orders")
public Long createOrder(@RequestBody CreateOrderReq req) {
    return orderService.create(req);
}
```

- `key` 是 **SpEL 表达式**，支持 `#参数名`、`#p0`、`#root`，也可以用 `#{}` 模板写法。
- 不填 `key` 时自动退化为 `类名:方法名:参数摘要`，适合无业务唯一键的场景。
- 执行成功不删 key，靠 TTL 自然释放；抛业务异常时按 `release-on-exception` 决定是否释放。
- 重复提交抛出 `IdempotentException`，在你的 `@RestControllerAdvice` 里转成 HTTP 429 即可。

## 二、滑动窗口限流

```java
@RateLimit(key = "#userId", permits = 5, window = 60)
@GetMapping("/reports")
public List<ReportVO> reports(Long userId) {
    return reportService.list(userId);
}
```

窗口内每个请求作为一个 ZSET 成员（score 是毫秒时间戳），每次进入先清理窗口外的成员再计数，
所以不会出现「固定窗口在 59s 和 61s 各放行一批」的两倍突发。
触发限流抛出 `RateLimitException`。

## 三、两步式异步 + 补偿

这是本项目的主要篇幅。核心是把「长事务」拆成两段：

1. **第一步（同步、事务内）**：校验、落主表、占资源；
2. **第二步（异步、事务外）**：调用外部服务、发消息、跑重活，失败可重试；
3. **兜底**：重试耗尽后执行补偿，避免脏数据悬挂。

```java
@Component
public class OrderNotifyHandler implements AsyncStageHandler<OrderEvent> {

    @Override
    public Class<OrderEvent> payloadType() {
        return OrderEvent.class;
    }

    @Override
    public void prepare(OrderEvent event) {
        // 第一步：同步阶段，写临时任务行 / 校验库存
    }

    @Override
    public void process(OrderEvent event) throws Exception {
        // 第二步：真正耗时的动作，比如调三方、发 MQ
    }

    @Override
    public void compensate(OrderEvent event) {
        // 重试耗尽后的回滚或告警
    }
}
```

```java
String taskId = asyncTemplate.submit("order-notify", event, handler);

AsyncTaskRecord record = asyncTemplate.query(taskId);
// record.getStatus() -> PENDING / RUNNING / SUCCESS / FAILED / COMPENSATING / COMPENSATED
```

关键设计：

- **任务级幂等**：`taskId = 场景 + 载荷摘要`，同一载荷重复提交只会执行一次，天然抵抗用户连点。
- **状态机完整**：每次流转都写回 Redis，接口可以拿 taskId 轮询，不必自己再建一张任务表。
- **退避重试**：第 n 次重试等待 `n * retry-delay`，重试次数与错误信息都留在记录里。
- **补偿可外挂**：`AsyncCompensationJob.compensate()` 是普通方法，可以挂 Spring `@Scheduled`，
  也可以在已有 XXL-JOB 的项目里直接当 JobHandler 调用，不必引入第二套调度。

## 目录结构

```
src/main/java/com/qintianhong/governance/
├── GovernanceAutoConfiguration.java   # 自动装配入口
├── GovernanceProperties.java          # 统一配置
├── idempotent/                        # @Idempotent + Lua + SpEL key
├── ratelimit/                         # @RateLimit + ZSET 滑动窗口
├── async/                             # 状态机 / 存储 / 编排 / 补偿
└── util/                              # 摘要与 JSON 编解码
```

Redis key 一览：

| Key | 类型 | 说明 |
| --- | --- | --- |
| `gv:idem:{表达式}` | String | 幂等占位，带 TTL |
| `gv:rate:{方法}:{表达式}` | ZSET | 滑动窗口成员，score 为毫秒时间戳 |
| `gv:async:task:{taskId}` | String | 任务记录 JSON |
| `gv:async:retry` | ZSET | 延迟队列，score 为下次执行时间 |

## 已知边界

- 目前只支持 Redis 作为幂等 / 限流 / 任务存储，SPI 抽象已留好（`AsyncTaskStore`）。
- `AsyncStageHandler.payloadType()` 需要显式返回载荷类型，补偿阶段靠它反序列化。
- 异步线程池为进程内线程池，多实例部署时任务补偿靠 Redis 延迟队列保证唯一性，但同一任务可能被多个实例同时拾取，
  生产环境建议配合分布式锁或把 `pollDue` 换成 `ZPOPMIN` 语义。
- 未发布到 Maven Central，需本地 `mvn install` 或在 CI 中 install。

## Roadmap

- [ ] 令牌桶 / 漏桶算法
- [ ] 幂等注解支持返回缓存结果（当前仅拦截重复请求）
- [ ] 任务表落库实现（`JdbcAsyncTaskStore`）
- [ ] Micrometer 指标：幂等拦截数、限流拒绝数、任务成功率
- [ ] Maven Central 发布

## License

MIT © 2026 Tianhong Qin
