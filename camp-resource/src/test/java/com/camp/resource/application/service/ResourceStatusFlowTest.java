package com.camp.resource.application.service;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.PageResult;
import com.camp.resource.domain.model.ResourceFilter;
import com.camp.resource.domain.model.ResourceTag;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.resource.domain.repository.ResourceTagRepository;
import com.camp.shared.model.Money;
import com.camp.shared.port.ResourceType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 状态流转经应用服务保存后能读回，非法流转被拒绝。 */
class ResourceStatusFlowTest {

    /** 内存仓储：存字段值（非对象引用），避免“改内存对象就算持久化”的假通过。 */
    private static class Row {
        long id; String accountId; String providerId; String status; String name;
        CloudResource toDomain() {
            CloudResource r = CloudResource.register(new com.camp.shared.port.CloudResourceSnapshot(
                    accountId, providerId, name, ResourceType.ECS, "r", "s", Money.ZERO, null, Map.of()));
            r.setId(id);
            if ("SUSPECTED_IDLE".equals(status)) r.transitTo(com.camp.resource.domain.model.ResourceStatus.SUSPECTED_IDLE);
            if ("RELEASED".equals(status)) r.transitTo(com.camp.resource.domain.model.ResourceStatus.RELEASED);
            return r;
        }
    }

    private final Map<Long, Row> rows = new LinkedHashMap<>();
    private long seq = 0;

    private final CloudResourceRepository repo = new CloudResourceRepository() {
        @Override
        public Optional<CloudResource> findByAccountAndProviderId(String accountId, String providerResourceId) {
            return rows.values().stream()
                    .filter(r -> r.accountId.equals(accountId) && r.providerId.equals(providerResourceId))
                    .findFirst().map(Row::toDomain);
        }

        @Override
        public Optional<CloudResource> findById(Long id) { return Optional.ofNullable(rows.get(id)).map(Row::toDomain); }

        @Override
        public List<CloudResource> findAll() { return rows.values().stream().map(Row::toDomain).toList(); }

        @Override
        public PageResult<CloudResource> search(ResourceFilter filter, int page, int size) {
            List<CloudResource> all = findAll();
            return PageResult.of(all, all.size(), page, size);
        }

        @Override
        public List<CloudResource> findExpiring(LocalDate today, int days) { return List.of(); }

        @Override
        public void save(CloudResource resource) {
            if (resource.getId() == null) resource.setId(++seq);
            Row row = new Row();
            row.id = resource.getId();
            row.accountId = resource.getAccountId();
            row.providerId = resource.getProviderResourceId();
            row.name = resource.getName();
            row.status = resource.getStatus().name();
            rows.put(row.id, row);
        }

        @Override
        public void delete(CloudResource resource) { rows.remove(resource.getId()); }
    };

    private final ResourceTagRepository tagRepo = new ResourceTagRepository() {
        @Override public List<ResourceTag> findByResourceId(Long resourceId) { return List.of(); }
        @Override public void save(Long resourceId, ResourceTag tag) { }
        @Override public void deleteByKey(Long resourceId, String key) { }
        @Override public void deleteAll(Long resourceId) { }
        @Override public void saveBatch(List<Long> resourceIds, ResourceTag tag) { }
        @Override public Map<String, Long> countByKey() { return Map.of(); }
        @Override public Map<String, Map<String, Long>> countByKeyValue() { return Map.of(); }
    };

    private final ResourceAppService service = new ResourceAppService(repo, tagRepo, (t, r, v) -> { });

    private CloudResource register(String providerId) {
        return service.register("acc-1", providerId, "res-" + providerId, ResourceType.ECS, "r", "s",
                Money.ZERO, null, "p1", "prod", "alice", Map.of());
    }

    @Test
    void transitPersistsStatusSoDetailReadsNewStatus() {
        CloudResource r = register("i-1");

        CloudResource after = service.transitStatus(r.getId(), "SUSPECTED_IDLE");
        assertEquals("SUSPECTED_IDLE", after.getStatus().name());
        assertEquals("SUSPECTED_IDLE", service.getById(r.getId()).getStatus().name());
    }

    @Test
    void illegalTransitIsRejectedAndStatusUnchanged() {
        CloudResource r = register("i-1");

        assertThrows(IllegalStateException.class,
                () -> service.transitStatus(r.getId(), "PENDING_CONFIRM"));
        assertEquals("RUNNING", service.getById(r.getId()).getStatus().name());
    }
}
