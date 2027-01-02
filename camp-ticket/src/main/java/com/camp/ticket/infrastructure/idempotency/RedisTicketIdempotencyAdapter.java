package com.camp.ticket.infrastructure.idempotency;

import com.camp.ticket.application.port.TicketOperationIdempotencyPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 工单操作 Redis 幂等适配器：
 * <ul>
 *   <li>SET key PENDING NX EX ttl 占位，未占到说明是重复提交 → 读取结果缓存（首次尚未完成时为 PENDING）；</li>
 *   <li>首次执行成功后 SET key JSON 覆盖占位并保留 TTL，后续重复提交直接返回缓存结果；</li>
 *   <li>首次执行抛异常时删除占位，允许修正后重试。</li>
 * </ul>
 */
@Component
public class RedisTicketIdempotencyAdapter implements TicketOperationIdempotencyPort {

    private static final Logger log = LoggerFactory.getLogger(RedisTicketIdempotencyAdapter.class);
    private static final String PENDING = "__PENDING__";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisTicketIdempotencyAdapter(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public <T> IdempotentResult<T> executeOnce(String key, Duration ttl, Supplier<T> supplier, Class<T> resultType) {
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, PENDING, ttl);
        if (!Boolean.TRUE.equals(acquired)) {
            String cached = redisTemplate.opsForValue().get(key);
            if (cached == null || PENDING.equals(cached)) {
                log.warn("[幂等] 操作处理中，忽略并发重复提交 key={}", key);
                return new IdempotentResult<>(null, true);
            }
            log.info("[幂等] 命中缓存，跳过重复执行 key={}", key);
            return new IdempotentResult<>(deserialize(cached, resultType), true);
        }
        try {
            T result = supplier.get();
            redisTemplate.opsForValue().set(key, serialize(result), ttl);
            return new IdempotentResult<>(result, false);
        } catch (RuntimeException e) {
            redisTemplate.delete(key);
            throw e;
        }
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("工单幂等结果序列化失败", e);
        }
    }

    private <T> T deserialize(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalStateException("工单幂等结果反序列化失败", e);
        }
    }
}
