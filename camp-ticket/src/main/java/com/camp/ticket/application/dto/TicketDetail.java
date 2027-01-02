package com.camp.ticket.application.dto;

import com.camp.shared.port.TicketType;
import com.camp.ticket.domain.model.LifecycleTicket;
import com.camp.ticket.domain.model.TicketStatus;
import com.camp.ticket.domain.model.TimelineNode;

import java.time.Instant;
import java.util.List;

/** 工单详情：聚合字段 + 按阶段展开的时间线（申请 → 审批 → 开通 → 续费/释放）。 */
public record TicketDetail(
        Long id,
        TicketType type,
        String applicant,
        String resourceId,
        String reason,
        TicketStatus status,
        Instant createdAt,
        List<TimelineNode> timeline
) {
    public static TicketDetail from(LifecycleTicket ticket) {
        return new TicketDetail(ticket.getId(), ticket.getType(), ticket.getApplicant(), ticket.getResourceId(),
                ticket.getReason(), ticket.getStatus(), ticket.getCreatedAt(), TimelineNode.of(ticket));
    }
}
