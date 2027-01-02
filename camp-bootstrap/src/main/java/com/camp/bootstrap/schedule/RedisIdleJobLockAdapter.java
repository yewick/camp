package com.camp.bootstrap.schedule;

import com.camp.idle.application.port.IdleJobLockPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/** 闲置判定任务 Redis 分布式锁：SET key NX EX ttl，任务结束（finally）释放。 */
@Component
public class RedisIdleJobLockAdapter implements IdleJobLockPort {

    private final StringRedisTemplate redisTemplate;

    public RedisIdleJobLockAdapter(StringRedisTemplate redisTemplate) {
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
