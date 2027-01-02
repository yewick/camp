package com.camp.cost.application.port;

import java.time.Duration;
import java.util.function.Supplier;

/** 成本任务分布式锁端口（实现位于 bootstrap，基于 Redis SETNX）：同账期同一时刻只允许一个导入执行。 */
public interface CostJobLockPort {

    /** 尝试获取锁执行 task；锁被占用时直接返回 false（跳过本次）。 */
    boolean tryRun(String key, Duration ttl, Supplier<Integer> task);
}
