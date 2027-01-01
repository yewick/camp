package com.camp.resource.infrastructure.idempotency;

import com.camp.resource.application.port.SyncIdempotencyPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/** Redis 幂等锁适配器：SET key NX EX ttl 实现分布式锁，任务结束（finally）释放。 */
@Component
public class RedisSyncIdempotencyAdapter implements SyncIdempotencyPort {

    private final StringRedisTemplate redisTemplate;

    public RedisSyncIdempotencyAdapter(StringRedisTemplate redisTemplate) {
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
