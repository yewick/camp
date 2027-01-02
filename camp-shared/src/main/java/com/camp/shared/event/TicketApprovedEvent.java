package com.camp.shared.event;

import com.camp.shared.port.TicketType;

/**
 * 工单审批通过事件：camp-ticket 发布，resource 订阅后流转资源状态，notification 订阅后通知申请人。
 */
public record TicketApprovedEvent(
        Long ticketId,
        TicketType type,
        String applicant,
        String resourceId,
        String operator,
        String comment
) implements DomainEvent {
}
