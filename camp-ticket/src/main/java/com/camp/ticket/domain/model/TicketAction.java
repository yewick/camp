package com.camp.ticket.domain.model;

import java.time.Instant;

/**
 * 工单流程流水：记录每一次状态迁移的操作人、意见与时间。
 * externalRef 为云侧执行回执（开通/续费/释放时非空），审批与驳回为空。at 为 null 时由仓储在落库时补当前时间。
 */
public record TicketAction(TicketStatus from, TicketStatus to, String operator, String comment, Instant at,
                           String externalRef) {

    /** 兼容四参构造：无云侧回执。 */
    public TicketAction(TicketStatus from, TicketStatus to, String operator, String comment, Instant at) {
        this(from, to, operator, comment, at, null);
    }
}
