package com.camp.ticket.domain.model;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 工单状态机：申请 → 审批(通过/驳回) → 开通 / 续费 / 释放。
 * 审批通过后的目标状态由工单类型决定：APPLY/PROVISION → PROVISIONED，RENEW → RENEWED，RELEASE → RELEASED。
 */
public enum TicketStatus {

    APPLYING,
    APPROVED,
    REJECTED,
    PROVISIONED,
    RENEWED,
    RELEASED;

    private static final Map<TicketStatus, Set<TicketStatus>> TRANSITIONS = new EnumMap<>(TicketStatus.class);

    static {
        TRANSITIONS.put(APPLYING, EnumSet.of(APPROVED, REJECTED));
        TRANSITIONS.put(APPROVED, EnumSet.of(PROVISIONED, RENEWED, RELEASED));
        TRANSITIONS.put(REJECTED, EnumSet.noneOf(TicketStatus.class));
        TRANSITIONS.put(PROVISIONED, EnumSet.of(RENEWED, RELEASED));
        TRANSITIONS.put(RENEWED, EnumSet.of(RELEASED));
        TRANSITIONS.put(RELEASED, EnumSet.noneOf(TicketStatus.class));
    }

    public boolean canTransitTo(TicketStatus target) {
        return TRANSITIONS.get(this).contains(target);
    }

    /** 审批通过后是否等待执行（开通/续费/释放任一动作均可发起）。 */
    public boolean isAwaitingExecution() {
        return this == APPROVED;
    }

    /** 终态：驳回或释放完成后不可再流转。 */
    public boolean isTerminal() {
        return this == REJECTED || this == RELEASED;
    }
}
