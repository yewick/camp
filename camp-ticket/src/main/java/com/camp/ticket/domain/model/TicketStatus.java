package com.camp.ticket.domain.model;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** 工单状态机：申请 → 审批(通过/驳回) → 开通 → 续费/释放。 */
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
        TRANSITIONS.put(APPROVED, EnumSet.of(PROVISIONED));
        TRANSITIONS.put(REJECTED, EnumSet.noneOf(TicketStatus.class));
        TRANSITIONS.put(PROVISIONED, EnumSet.of(RENEWED, RELEASED));
        TRANSITIONS.put(RENEWED, EnumSet.of(RELEASED));
        TRANSITIONS.put(RELEASED, EnumSet.noneOf(TicketStatus.class));
    }

    public boolean canTransitTo(TicketStatus target) {
        return TRANSITIONS.get(this).contains(target);
    }
}
