package com.camp.bootstrap.adapter;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.PageResult;
import com.camp.resource.domain.model.ResourceFilter;
import com.camp.resource.domain.model.ResourceStatus;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.shared.model.Money;
import com.camp.shared.port.BillingPort.BillLine;
import com.camp.shared.port.CloudResourceSnapshot;
import com.camp.shared.port.ResourceType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MockBillingAdapterTest {

    private static CloudResource resource(String accountId, String providerId, ResourceType type,
                                          String cost, String project, ResourceStatus status) {
        CloudResource r = CloudResource.register(new CloudResourceSnapshot(accountId, providerId, providerId,
                type, "cn-hangzhou", "spec", Money.of(cost), LocalDate.now().plusDays(30), Map.of(),
                project, "prod", "owner"));
        if (status == ResourceStatus.RELEASED) r.transitTo(ResourceStatus.RELEASED);
        return r;
    }

    private CloudResourceRepository repo(List<CloudResource> resources) {
        return new CloudResourceRepository() {
            public Optional<CloudResource> findByAccountAndProviderId(String a, String p) { return Optional.empty(); }
            public Optional<CloudResource> findById(Long id) { return Optional.empty(); }
            public List<CloudResource> findAll() { return resources; }
            public PageResult<CloudResource> search(ResourceFilter f, int p, int s) { return null; }
            public List<CloudResource> findExpiring(LocalDate t, int d) { return List.of(); }
            public void save(CloudResource r) { }
            public void delete(CloudResource r) { }
        };
    }

    @Test
    void aggregatesActiveResourcesByProjectAndTypeAndSkipsReleased() {
        List<CloudResource> resources = List.of(
                resource("a", "i-1", ResourceType.ECS, "680.00", "order", ResourceStatus.RUNNING),
                resource("a", "i-2", ResourceType.ECS, "320.00", "order", ResourceStatus.SUSPECTED_IDLE),
                resource("a", "rm-1", ResourceType.RDS, "1450.00", "order", ResourceStatus.RUNNING),
                resource("a", "lb-1", ResourceType.SLB, "100.00", null, ResourceStatus.RUNNING),
                resource("a", "i-3", ResourceType.ECS, "999.00", "order", ResourceStatus.RELEASED));
        MockBillingAdapter adapter = new MockBillingAdapter(repo(resources));

        List<BillLine> lines = adapter.fetchMonthlyBills("2026-12");

        assertEquals(3, lines.size());
        BillLine ecs = lines.stream().filter(l -> l.project().equals("order") && l.resourceType() == ResourceType.ECS)
                .findFirst().orElseThrow();
        assertEquals(Money.of("1000.00"), ecs.amount());
        assertTrue(lines.stream().anyMatch(l -> l.project().equals("order") && l.resourceType() == ResourceType.RDS));
        BillLine unassigned = lines.stream().filter(l -> l.project().equals(MockBillingAdapter.UNASSIGNED_PROJECT))
                .findFirst().orElseThrow();
        assertEquals(Money.of("100.00"), unassigned.amount());
    }
}
