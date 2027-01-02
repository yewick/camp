package com.camp.ticket.domain.model;

import com.camp.shared.port.TicketType;

/** 工单列表筛选条件：各字段为 null 表示不限。 */
public record TicketFilter(
        TicketStatus status,
        TicketType type,
        String applicant,
        String resourceId
) {
    public static TicketFilter none() {
        return new TicketFilter(null, null, null, null);
    }
}
