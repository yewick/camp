package com.camp.resource.application.service;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.shared.model.Money;
import com.camp.shared.port.CloudProviderPort;
import com.camp.shared.port.CloudResourceSnapshot;
import com.camp.shared.port.ResourceType;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ResourceSyncAppServiceTest {

    /** 内存仓储：以 (accountId, providerId) 为键，模拟唯一键 upsert 的幂等语义。 */
    private static class InMemoryRepository implements CloudResourceRepository {
        final Map<String, CloudResource> store = new HashMap<>();

        private String key(String accountId, String providerId) { return accountId + "/" + providerId; }

        @Override
        public Optional<CloudResource> findByAccountAndProviderId(String accountId, String providerResourceId) {
            return Optional.ofNullable(store.get(key(accountId, providerResourceId)));
        }

        @Override
        public List<CloudResource> findAll() { return List.copyOf(store.values()); }

        @Override
        public void save(CloudResource resource) {
            store.put(key(resource.getAccountId(), resource.getProviderResourceId()), resource);
        }
    }

    @Test
    void syncTwiceIsIdempotent() {
        CloudResourceSnapshot snapshot = new CloudResourceSnapshot("acc-1", "i-1", "name",
                ResourceType.ECS, "cn-hangzhou", "ecs.small", Money.of("100"), null, Map.of("k", "v"));
        CloudProviderPort port = new CloudProviderPort() {
            @Override
            public List<CloudResourceSnapshot> listResources(String accountId) { return List.of(snapshot); }

            @Override
            public void executeLifecycleAction(LifecycleAction action) { }
        };
        InMemoryRepository repository = new InMemoryRepository();
        ResourceSyncAppService service = new ResourceSyncAppService(port, repository);

        service.syncAccount("acc-1");
        service.syncAccount("acc-1");

        assertEquals(1, repository.findAll().size());
    }
}
