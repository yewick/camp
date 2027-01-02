package com.camp.ticket.application.service;

import com.camp.shared.event.TicketApprovedEvent;
import com.camp.shared.event.TicketStatusChangedEvent;
import com.camp.shared.model.NotFoundException;
import com.camp.shared.port.CloudProviderPort;
import com.camp.shared.port.CloudProviderPort.CloudActionReceipt;
import com.camp.shared.port.CloudResourceSnapshot;
import com.camp.shared.port.ResourceLifecyclePort;
import com.camp.shared.port.TicketType;
import com.camp.ticket.application.port.TicketOperationIdempotencyPort;
import com.camp.ticket.domain.model.LifecycleTicket;
import com.camp.ticket.domain.model.TicketAction;
import com.camp.ticket.domain.model.TicketFilter;
import com.camp.ticket.domain.model.TicketStatus;
import com.camp.ticket.domain.repository.LifecycleTicketRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TicketAppServiceTest {

    /** 内存工单仓储：存字段快照（含流水），读回时重建领域对象。 */
    private static class Row {
        long id; TicketType type; String applicant; String resourceId; String reason;
        TicketStatus status; List<TicketAction> actions = new ArrayList<>();
    }

    private final Map<Long, Row> rows = new HashMap<>();
    private long seq = 0;

    private final LifecycleTicketRepository repository = new LifecycleTicketRepository() {
        public Optional<LifecycleTicket> findById(Long id) {
            Row row = rows.get(id);
            if (row == null) return Optional.empty();
            LifecycleTicket t = new LifecycleTicket(row.type, row.applicant, row.resourceId, row.reason);
            t.setId(row.id);
            t.restoreStatus(row.status);
            row.actions.forEach(t::restoreAction);
            return Optional.of(t);
        }

        public List<LifecycleTicket> search(TicketFilter filter) {
            return rows.values().stream()
                    .filter(r -> filter.status() == null || r.status == filter.status())
                    .filter(r -> filter.type() == null || r.type == filter.type())
                    .filter(r -> filter.applicant() == null || filter.applicant().equals(r.applicant))
                    .filter(r -> filter.resourceId() == null || filter.resourceId().equals(r.resourceId))
                    .map(r -> findById(r.id).orElseThrow())
                    .toList();
        }

        public void save(LifecycleTicket ticket) {
            if (ticket.getId() == null) {
                ticket.setId(++seq);
                Row row = new Row();
                row.id = ticket.getId();
                row.type = ticket.getType();
                row.applicant = ticket.getApplicant();
                row.resourceId = ticket.getResourceId();
                rows.put(row.id, row);
            }
            Row row = rows.get(ticket.getId());
            row.reason = ticket.getReason();
            row.status = ticket.getStatus();
            for (TicketAction pending : ticket.pendingActions()) {
                row.actions.add(pending);
            }
            ticket.markActionsPersisted(ticket.pendingActions().size());
        }

        public void delete(Long id) { rows.remove(id); }
    };

    /** 内存幂等缓存：同一 key 第二次调用不执行 supplier，直接返回缓存。 */
    private final Map<String, Object> idempotencyCache = new HashMap<>();
    private final TicketOperationIdempotencyPort idempotencyPort = new TicketOperationIdempotencyPort() {
        @SuppressWarnings("unchecked")
        public <T> IdempotentResult<T> executeOnce(String key, Duration ttl, Supplier<T> supplier, Class<T> resultType) {
            if (idempotencyCache.containsKey(key)) {
                Object cached = idempotencyCache.get(key);
                if (cached instanceof LifecycleTicket c) {
                    // 模拟 JSON 反序列化后的独立副本
                    LifecycleTicket copy = new LifecycleTicket(c.getType(), c.getApplicant(), c.getResourceId(), c.getReason());
                    copy.setId(c.getId());
                    copy.restoreStatus(c.getStatus());
                    c.getActions().forEach(copy::restoreAction);
                    return new IdempotentResult<>((T) copy, true);
                }
                return new IdempotentResult<>((T) cached, true);
            }
            T result = supplier.get();
            idempotencyCache.put(key, result);
            return new IdempotentResult<>(result, false);
        }
    };

    private final List<CloudProviderPort.ActionType> cloudCalls = new ArrayList<>();
    private final CloudProviderPort cloudProviderPort = new CloudProviderPort() {
        public List<CloudResourceSnapshot> listResources(String accountId) { return List.of(); }
        public void executeLifecycleAction(LifecycleAction action) { }
        public CloudActionReceipt executeResourceLifecycle(String resourceRef, ActionType type) {
            cloudCalls.add(type);
            return new CloudActionReceipt("MOCK-" + type + "-" + cloudCalls.size(), "ok");
        }
    };

    private final List<String> resourceTransitions = new ArrayList<>();
    private final ResourceLifecyclePort resourceLifecyclePort = new ResourceLifecyclePort() {
        public boolean markPendingConfirm(String providerResourceId) {
            resourceTransitions.add("PENDING_CONFIRM:" + providerResourceId);
            return true;
        }
        public boolean markReleased(String providerResourceId) {
            resourceTransitions.add("RELEASED:" + providerResourceId);
            return true;
        }
        public boolean extendExpire(String providerResourceId) {
            resourceTransitions.add("RENEW:" + providerResourceId);
            return true;
        }
    };

    private final List<Object> events = new ArrayList<>();
    private final ApplicationEventPublisher eventPublisher = events::add;

    /** 直接执行回调的事务模板（不依赖 Spring 事务管理器）。 */
    private final TransactionTemplate transactionTemplate = new TransactionTemplate() {
        @Override
        public <T> T execute(TransactionCallback<T> action) {
            return action.doInTransaction(null);
        }
    };

    private TicketAppService service() {
        return new TicketAppService(repository, resourceLifecyclePort, cloudProviderPort, idempotencyPort,
                eventPublisher, transactionTemplate);
    }

    @Test
    void approvePublishesApprovedEventAndIsIdempotent() {
        TicketAppService service = service();
        LifecycleTicket ticket = service.apply(TicketType.RELEASE, "zhangwei", "i-0a1b2c3d", "业务下线");

        LifecycleTicket first = service.approve(ticket.getId(), "bob", "同意");
        LifecycleTicket second = service.approve(ticket.getId(), "bob", "同意");

        assertEquals(TicketStatus.APPROVED, first.getStatus());
        assertEquals(TicketStatus.APPROVED, second.getStatus());
        assertEquals(1, rows.get(ticket.getId()).actions.size(), "重复审批不产生第二条流水");
        assertEquals(1, events.size(), "重复审批不重复发布事件");
        assertInstanceOf(TicketApprovedEvent.class, events.get(0));
    }

    @Test
    void rejectIsIdempotentAndTicketBecomesDeletable() {
        TicketAppService service = service();
        LifecycleTicket ticket = service.apply(TicketType.APPLY, "alice", "i-9", "申请新资源");

        service.reject(ticket.getId(), "admin", "预算不足");
        service.reject(ticket.getId(), "admin", "预算不足");

        assertEquals(TicketStatus.REJECTED, rows.get(ticket.getId()).status);
        assertEquals(1, rows.get(ticket.getId()).actions.size());
        assertEquals(1, events.size());
        assertInstanceOf(TicketStatusChangedEvent.class, events.get(0));

        service.delete(ticket.getId());
        assertTrue(rows.isEmpty(), "驳回的工单可删除");
    }

    @Test
    void deleteRejectsNonRejectedTickets() {
        TicketAppService service = service();
        LifecycleTicket ticket = service.apply(TicketType.APPLY, "alice", "i-9", null);
        assertThrows(IllegalStateException.class, () -> service.delete(ticket.getId()));
    }

    @Test
    void executeReleaseCallsCloudTransitionsResourceAndRecordsReceiptOnce() {
        TicketAppService service = service();
        LifecycleTicket ticket = service.apply(TicketType.RELEASE, "zhangwei", "i-0a1b2c3d", "下线");
        service.approve(ticket.getId(), "bob", "同意");

        LifecycleTicket executed = service.execute(ticket.getId(), "ops");
        service.execute(ticket.getId(), "ops");

        assertEquals(TicketStatus.RELEASED, executed.getStatus());
        assertEquals(List.of(CloudProviderPort.ActionType.RELEASE), cloudCalls, "重复执行不重复调用云 API");
        assertEquals(List.of("RELEASED:i-0a1b2c3d"), resourceTransitions);
        Row row = rows.get(ticket.getId());
        assertEquals(2, row.actions.size(), "审批 + 执行两条流水");
        assertEquals("MOCK-RELEASE-1", row.actions.get(1).externalRef());
    }

    @Test
    void executeRenewAndProvisionMapToOwnActions() {
        TicketAppService service = service();
        LifecycleTicket renew = service.apply(TicketType.RENEW, "a", "i-1", "续费");
        service.approve(renew.getId(), "bob", null);
        assertEquals(TicketStatus.RENEWED, service.execute(renew.getId(), "ops").getStatus());

        LifecycleTicket provision = service.apply(TicketType.PROVISION, "a", "i-2", "开通");
        service.approve(provision.getId(), "bob", null);
        assertEquals(TicketStatus.PROVISIONED, service.execute(provision.getId(), "ops").getStatus());

        assertEquals(List.of(CloudProviderPort.ActionType.RENEW, CloudProviderPort.ActionType.PROVISION), cloudCalls);
        assertEquals(List.of("RENEW:i-1", "PENDING_CONFIRM:i-2"), resourceTransitions);
    }

    @Test
    void executeRequiresApproval() {
        TicketAppService service = service();
        LifecycleTicket ticket = service.apply(TicketType.RELEASE, "a", "i-1", null);
        assertThrows(IllegalStateException.class, () -> service.execute(ticket.getId(), "ops"));
        assertTrue(cloudCalls.isEmpty());
    }

    @Test
    void unknownTicketThrowsNotFound() {
        TicketAppService service = service();
        assertThrows(NotFoundException.class, () -> service.detail(99L));
        assertThrows(NotFoundException.class, () -> service.approve(99L, "bob", null));
    }

    @Test
    void listFiltersByStatusTypeApplicantAndResource() {
        TicketAppService service = service();
        service.apply(TicketType.RELEASE, "zhangwei", "i-1", "a");
        LifecycleTicket second = service.apply(TicketType.RENEW, "chenyu", "i-2", "b");
        service.reject(second.getId(), "admin", "no");

        assertEquals(2, service.list(TicketFilter.none()).size());
        assertEquals(1, service.list(new TicketFilter(TicketStatus.REJECTED, null, null, null)).size());
        assertEquals(1, service.list(new TicketFilter(null, TicketType.RELEASE, null, null)).size());
        assertEquals(1, service.list(new TicketFilter(null, null, "chenyu", null)).size());
        assertEquals(1, service.list(new TicketFilter(null, null, null, "i-1")).size());
    }

    @Test
    void detailContainsTimelineFromApplyToExecute() {
        TicketAppService service = service();
        LifecycleTicket ticket = service.apply(TicketType.RELEASE, "zhangwei", "i-0a1b2c3d", "业务下线");
        service.approve(ticket.getId(), "bob", "同意");
        service.execute(ticket.getId(), "ops");

        var detail = service.detail(ticket.getId());

        assertEquals(TicketStatus.RELEASED, detail.status());
        assertEquals(3, detail.timeline().size());
        assertEquals("申请", detail.timeline().get(0).stage());
        assertEquals("审批", detail.timeline().get(1).stage());
        assertEquals("释放", detail.timeline().get(2).stage());
    }

    @Test
    void aggregateRoundTripsThroughJsonForIdempotencyCache() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper()
                .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        LifecycleTicket ticket = new LifecycleTicket(TicketType.RELEASE, "zhangwei", "i-1", "下线");
        ticket.setId(5L);
        ticket.approve("bob", "同意");
        ticket.complete("MOCK-RELEASE-1");
        ticket.markActionsPersisted(ticket.pendingActions().size());

        String json = om.writeValueAsString(ticket);
        assertTrue(!json.contains("persistedActionCount"), "内部计数不进入 JSON 响应");
        LifecycleTicket copy = om.readValue(json, LifecycleTicket.class);

        assertEquals(5L, copy.getId());
        assertEquals(TicketType.RELEASE, copy.getType());
        assertEquals(TicketStatus.RELEASED, copy.getStatus());
        assertEquals("下线", copy.getReason());
        assertEquals(2, copy.getActions().size());
        assertEquals("MOCK-RELEASE-1", copy.getActions().get(1).externalRef());
        assertTrue(copy.pendingActions().isEmpty());
    }
}
