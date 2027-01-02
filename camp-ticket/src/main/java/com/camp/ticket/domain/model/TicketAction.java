package com.camp.ticket.domain.model;

import java.time.Instant;

/** 工单流程流水：记录每一次状态迁移的操作人、意见与时间。 */
public record TicketAction(TicketStatus from, TicketStatus to, String operator, String comment, Instant at) {
}
