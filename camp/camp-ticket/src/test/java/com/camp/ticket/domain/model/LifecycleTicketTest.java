package com.camp.ticket.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LifecycleTicketTest {

    @Test
    void fullLifecycleRecordsActions() {
        LifecycleTicket ticket = new LifecycleTicket("alice", "i-1");
        ticket.approve("bob", "同意");
        ticket.markProvisioned("system");
        ticket.renew("system");
        ticket.release("system", "到期释放");

        assertEquals(TicketStatus.RELEASED, ticket.getStatus());
        assertEquals(4, ticket.getActions().size());
        assertEquals(TicketStatus.APPLYING, ticket.getActions().get(0).from());
        assertEquals(TicketStatus.RELEASED, ticket.getActions().get(3).to());
    }

    @Test
    void cannotProvisionWithoutApproval() {
        LifecycleTicket ticket = new LifecycleTicket("alice", "i-1");
        assertThrows(IllegalStateException.class, () -> ticket.markProvisioned("system"));
    }

    @Test
    void rejectedIsTerminal() {
        LifecycleTicket ticket = new LifecycleTicket("alice", "i-1");
        ticket.reject("bob", "预算不足");
        assertThrows(IllegalStateException.class, () -> ticket.approve("bob", "again"));
    }
}
