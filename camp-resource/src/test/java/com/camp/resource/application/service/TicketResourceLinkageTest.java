package com.camp.resource.application.service;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.PageResult;
import com.camp.resource.domain.model.ResourceFilter;
import com.camp.resource.domain.model.ResourceStatus;
import com.camp.resource.domain.model.ResourceTag;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.resource.domain.repository.ResourceTagRepository;
import com.camp.shared.event.TicketApprovedEvent;
import com.camp.shared.model.Money;
import com.camp.shared.port.CloudResourceSnapshot;
import com.camp.shared.port.ResourceType;
import com.camp.shared.port.TicketType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 工单联动：审批通过 → 资源待确认；释放执行 → 已释放；续费执行 → 到期日顺延；均幂等。 */
class TicketResourceLinkageTest {

    private static class Row {
        long id; String accountId; String providerId; String name; String status; LocalDate expireDate;
        CloudResource toDomain() {
            CloudResource r = CloudResource.register(new CloudResourceSnapshot(
                    accountId, providerId, name, ResourceType.ECS, "r", "s", Money.ZERO, expireDate, Map.of()));
            r.setId(id);
            if ("SUSPECTED_IDLE".equals(status)) r.transitTo(ResourceStatus.SUSPECTED_IDLE);
            if ("PENDING_CONFIRM".equals(status)) r.applyApprovalTransit(ResourceStatus.PENDING_CONFIRM);
            if ("RELEASED".equals(status)) r.applyApprovalTransit(ResourceStatus.RELEASED);
            return r;
        }
    }

    private final Map<Long, Row> rows = new LinkedHashMap<>();
    private long seq = 0;

    private final CloudResourceRepository repo = new CloudResourceRepository() {
        public Optional<CloudResource> findByAccountAndProviderId(String a, String p) {
            return rows.values().stream().filter(r -> r.accountId.equals(a) && r.providerId.equals(p))
                    .findFirst().map(Row::toDomain);
        }
        public Optional<CloudResource> findById(Long id) { return Optional.ofNullable(rows.get(id)).map(Row::toDomain); }
        public List<CloudResource> findAll() { return rows.values().stream().map(Row::toDomain).toList(); }
        public PageResult<CloudResource> search(ResourceFilter f, int page, int size) {
            List<CloudResource> all = findAll();
            return PageResult.of(all, all.size(), page, size);
        }
        public List<CloudResource> findExpiring(LocalDate today, int days) { return List.of(); }
        public void save(CloudResource r) {
            if (r.getId() == null) r.setId(++seq);
            Row row = rows.computeIfAbsent(r.getId(), k -> { Row x = new Row(); x.id = r.getId(); return x; });
            row.accountId = r.getAccountId();
            row.providerId = r.getProviderResourceId();
            row.name = r.getName();
            row.status = r.getStatus().name();
            row.expireDate = r.getExpireDate();
        }
        public void delete(CloudResource r) { rows.remove(r.getId()); }
    };

    private final ResourceTagRepository tagRepo = new ResourceTagRepository() {
        public List<ResourceTag> findByResourceId(Long id) { return List.of(); }
        public void save(Long id, ResourceTag t) { }
        public void deleteByKey(Long id, String key) { }
        public void deleteAll(Long id) { }
        public void saveBatch(List<Long> ids, ResourceTag t) { }
        public Map<String, Long> countByKey() { return Map.of(); }
        public Map<String, Map<String, Long>> countByKeyValue() { return Map.of(); }
    };

    private final ResourceAppService service = new ResourceAppService(repo, tagRepo, (t, r, v) -> { });

    private CloudResource register(String providerId, LocalDate expireDate) {
        return service.register("acc-1", providerId, "res-" + providerId, ResourceType.ECS, "r", "s",
                Money.ZERO, expireDate, "p1", "prod", "alice", Map.of());
    }

    @Test
    void approveReleaseTicketMarksPendingConfirmThenReleaseMarksReleased() {
        CloudResource r = register("i-1", null);

        assertTrue(service.markPendingConfirm("i-1"));
        assertEquals(ResourceStatus.PENDING_CONFIRM, service.getById(r.getId()).getStatus());
        assertFalse(service.markPendingConfirm("i-1"), "已在待确认，重复调用不流转");

        assertTrue(service.markReleased("i-1"));
        assertEquals(ResourceStatus.RELEASED, service.getById(r.getId()).getStatus());
        assertFalse(service.markReleased("i-1"), "已释放，重复调用不流转");
    }

    @Test
    void approvedEventOnlyTransitionsRenewAndReleaseTickets() {
        CloudResource r = register("i-1", null);
        TicketApprovedListener listener = new TicketApprovedListener(service);

        listener.onTicketApproved(new TicketApprovedEvent(1L, TicketType.APPLY, "a", "i-1", "bob", null));
        listener.onTicketApproved(new TicketApprovedEvent(2L, TicketType.PROVISION, "a", "i-1", "bob", null));
        assertEquals(ResourceStatus.RUNNING, service.getById(r.getId()).getStatus(), "申请/开通类不触发资源流转");

        listener.onTicketApproved(new TicketApprovedEvent(3L, TicketType.RELEASE, "a", "i-1", "bob", "同意"));
        assertEquals(ResourceStatus.PENDING_CONFIRM, service.getById(r.getId()).getStatus());
    }

    @Test
    void unknownResourceIsNoop() {
        assertFalse(service.markPendingConfirm("ghost"));
        assertFalse(service.markReleased("ghost"));
        assertFalse(service.extendExpire("ghost"));
    }

    @Test
    void renewExtendsExpiryFromTodayOrExistingDate() {
        CloudResource expiring = register("i-1", LocalDate.now().plusDays(10));
        assertTrue(service.extendExpire("i-1"));
        assertEquals(LocalDate.now().plusMonths(12), service.getById(expiring.getId()).getExpireDate());

        CloudResource far = register("i-2", LocalDate.now().plusMonths(18));
        assertTrue(service.extendExpire("i-2"));
        assertEquals(LocalDate.now().plusMonths(30), service.getById(far.getId()).getExpireDate());

        service.markReleased("i-2");
        assertFalse(service.extendExpire("i-2"), "已释放资源不续费");
    }
}
