package com.camp.ticket.domain.model;

import com.camp.shared.port.TicketType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void applyRequiresTypeApplicantAndResource() {
        assertThrows(IllegalArgumentException.class, () -> new LifecycleTicket(null, "a", "r", null));
        assertThrows(IllegalArgumentException.class, () -> new LifecycleTicket(TicketType.RELEASE, " ", "r", null));
        assertThrows(IllegalArgumentException.class, () -> new LifecycleTicket(TicketType.RELEASE, "a", "", null));
    }

    @Test
    void releaseTicketCompletesDirectlyToReleased() {
        LifecycleTicket ticket = new LifecycleTicket(TicketType.RELEASE, "alice", "i-1", "下线");
        ticket.approve("bob", "同意");
        ticket.requireExecutable();
        ticket.complete("MOCK-RELEASE-1");

        assertEquals(TicketStatus.RELEASED, ticket.getStatus());
        TicketAction last = ticket.getActions().get(1);
        assertEquals(TicketStatus.APPROVED, last.from());
        assertEquals(TicketStatus.RELEASED, last.to());
        assertEquals("system", last.operator());
        assertEquals("MOCK-RELEASE-1", last.externalRef());
        assertTrue(last.comment().contains("释放完成"));
        assertNull(last.at(), "落库时间由仓储回填");
    }

    @Test
    void renewAndProvisionTicketsCompleteToOwnTargets() {
        LifecycleTicket renew = new LifecycleTicket(TicketType.RENEW, "alice", "i-1", "续一年");
        renew.approve("bob", "同意");
        renew.complete("MOCK-RENEW-1");
        assertEquals(TicketStatus.RENEWED, renew.getStatus());
        assertThrows(IllegalStateException.class, renew::requireExecutable);

        LifecycleTicket provision = new LifecycleTicket(TicketType.PROVISION, "alice", "i-2", "新购");
        provision.approve("bob", "同意");
        provision.complete("MOCK-PROVISION-1");
        assertEquals(TicketStatus.PROVISIONED, provision.getStatus());
    }

    @Test
    void requireExecutableRejectsBeforeApprovalAndAfterReject() {
        LifecycleTicket applying = new LifecycleTicket(TicketType.RELEASE, "alice", "i-1", null);
        assertThrows(IllegalStateException.class, applying::requireExecutable);
        applying.reject("bob", "不同意");
        assertThrows(IllegalStateException.class, applying::requireExecutable);
    }

    @Test
    void onlyApplyingTicketCanBeUpdatedAndTypeIsImmutable() {
        LifecycleTicket ticket = new LifecycleTicket(TicketType.APPLY, "alice", "i-1", "初始");
        ticket.update("改原因", null);
        assertEquals("改原因", ticket.getReason());
        assertThrows(IllegalArgumentException.class, () -> ticket.update(null, TicketType.RELEASE));

        ticket.approve("bob", "同意");
        assertThrows(IllegalStateException.class, () -> ticket.update("不合法", null));
    }

    @Test
    void pendingActionsTrackUnpersistedAppends() {
        LifecycleTicket ticket = new LifecycleTicket(TicketType.APPLY, "alice", "i-1", null);
        ticket.approve("bob", "同意");
        assertEquals(1, ticket.pendingActions().size());

        ticket.markActionsPersisted(1);
        assertTrue(ticket.pendingActions().isEmpty());
        assertNotNull(ticket.getActions().get(0).at());

        ticket.complete("R-1");
        assertEquals(1, ticket.pendingActions().size());
        assertEquals(TicketStatus.PROVISIONED, ticket.pendingActions().get(0).to());
    }

    @Test
    void timelineContainsApplyThenEachAction() {
        LifecycleTicket ticket = new LifecycleTicket(TicketType.RENEW, "alice", "i-1", "到期续费");
        ticket.setId(7L);
        ticket.approve("bob", "同意");
        ticket.complete("MOCK-RENEW-1");
        ticket.markActionsPersisted(ticket.pendingActions().size());

        List<TimelineNode> nodes = TimelineNode.of(ticket);

        assertEquals(3, nodes.size());
        assertEquals("申请", nodes.get(0).stage());
        assertEquals("alice", nodes.get(0).operator());
        assertEquals("到期续费", nodes.get(0).comment());
        assertEquals("审批", nodes.get(1).stage());
        assertEquals("通过", nodes.get(1).result());
        assertEquals("bob", nodes.get(1).operator());
        assertEquals("续费", nodes.get(2).stage());
        assertEquals("续费完成", nodes.get(2).result());
        assertEquals("MOCK-RENEW-1", nodes.get(2).externalRef());
        assertNotNull(nodes.get(2).at());
    }
}
