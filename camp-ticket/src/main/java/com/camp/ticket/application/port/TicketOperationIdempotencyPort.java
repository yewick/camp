package com.camp.ticket.application.port;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 工单操作幂等端口（Redis SETNX）：同一幂等键在 TTL 内只执行一次，
 * 重复提交直接返回首次执行的缓存结果，不重复触发云 API 与资源状态流转。
 */
public interface TicketOperationIdempotencyPort {

    /**
     * 以幂等键执行一次任务。
     * <ul>
     *   <li>键不存在：SETNX 占位 → 执行 supplier → 缓存结果；</li>
     *   <li>键已存在：不再执行 supplier，返回首次结果缓存（首次执行尚未完成时 cachedResult 为 null，调用方应提示处理中）。</li>
     * </ul>
     * supplier 抛异常时释放占位，允许修正后重试。
     */
    <T> IdempotentResult<T> executeOnce(String key, Duration ttl, Supplier<T> supplier, Class<T> resultType);

    /** 幂等执行结果：result 为首次结果（或缓存结果），replayed=true 表示命中了幂等键、本次未执行。 */
    record IdempotentResult<T>(T result, boolean replayed) {
    }
}
