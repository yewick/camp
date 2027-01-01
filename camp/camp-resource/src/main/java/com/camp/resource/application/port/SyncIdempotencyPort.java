package com.camp.resource.application.port;

import java.time.Duration;
import java.util.function.Supplier;

/** 出站端口：同步幂等键 / 分布式锁（Redis 实现，防止定时任务并发重复同步）。 */
public interface SyncIdempotencyPort {

    /**
     * 以 key 为锁执行给定任务。返回 true 表示抢到锁并执行；false 表示已有同 key 任务在跑，跳过。
     * 任务抛异常时释放锁。
     */
    boolean tryRun(String key, Duration ttl, Supplier<Integer> task);
}
