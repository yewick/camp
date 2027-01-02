package com.camp.idle.application.port;

import java.time.Duration;
import java.util.function.Supplier;

/** 闲置判定任务分布式锁端口：同一定时任务同一时刻只允许一个实例执行（实现位于 bootstrap，基于 Redis SETNX）。 */
public interface IdleJobLockPort {

    /** 尝试获取锁执行 task；锁被占用时直接返回 false（跳过本次）。 */
    boolean tryRun(String key, Duration ttl, Supplier<Integer> task);
}
