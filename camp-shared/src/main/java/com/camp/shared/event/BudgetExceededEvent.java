package com.camp.shared.event;

import com.camp.shared.model.Money;

/** 预算超支事件：camp-cost 发布（M4 接入发布侧），notification 订阅后发送超支预警。 */
public record BudgetExceededEvent(
        String project,
        String month,
        Money budget,
        Money actual,
        String receiver
) implements DomainEvent {
}
