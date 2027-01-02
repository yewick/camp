package com.camp.bootstrap.schedule;

import com.camp.cost.application.port.CostJobLockPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/** 成本任务 Redis 分布式锁：SET key NX EX ttl，任务结束（finally）释放。 */
@Component
public class RedisCostJobLockAdapter implements CostJobLockPort {

    private final StringRedisTemplate redisTemplate;

    public RedisCostJobLockAdapter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean tryRun(String key, Duration ttl, Supplier<Integer> task) {
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, "1", ttl);
        if (!Boolean.TRUE.equals(acquired)) {
            return false;
        }
        try {
            task.get();
            return true;
        } finally {
            redisTemplate.delete(key);
        }
    }
}
