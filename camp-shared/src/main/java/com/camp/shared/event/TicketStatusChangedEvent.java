package com.camp.shared.event;

import com.camp.shared.port.TicketType;

/**
 * 工单状态流转事件（审批通过除外，审批通过单独发布 {@link TicketApprovedEvent}）：
 * camp-ticket 发布，notification 订阅后通知申请人驳回/开通/续费/释放结果。
 */
public record TicketStatusChangedEvent(
        Long ticketId,
        TicketType type,
        String fromStatus,
        String toStatus,
        String applicant,
        String resourceId,
        String operator,
        String comment
) implements DomainEvent {
}
