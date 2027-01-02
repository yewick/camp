package com.camp.shared.event;

import java.time.LocalDate;

/**
 * 闲置判定命中事件：camp-idle 发布，notification 订阅后发送闲置预警。
 * newlyIdle=true 表示本次发生了 RUNNING→SUSPECTED_IDLE 的流转（新的一次闲置事件）；
 * 为 false 表示资源已处于疑似闲置状态、本次只是持续命中。
 */
public record IdleDetectedEvent(
        String accountId,
        String providerResourceId,
        String resourceName,
        String owner,
        Long ruleId,
        String ruleName,
        int consecutiveDays,
        LocalDate detectedOn,
        boolean newlyIdle
) implements DomainEvent {
}
