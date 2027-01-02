package com.camp.resource.application.service;

import com.camp.resource.application.port.SyncIdempotencyPort;
import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.PageResult;
import com.camp.resource.domain.model.ResourceFilter;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.resource.domain.repository.ResourceTagRepository;
import com.camp.shared.model.Money;
import com.camp.shared.port.CloudProviderPort;
import com.camp.shared.port.CloudResourceSnapshot;
import com.camp.shared.port.NotifyPort;
import com.camp.shared.port.ResourceType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResourceSyncAppServiceTest {

    /** 内存仓储：以 (accountId, providerId) 为键，模拟唯一键 upsert 的幂等语义。 */
    private static class InMemoryRepository implements CloudResourceRepository {
        final Map<String, CloudResource> store = new HashMap<>();
        private long seq = 0;

        private String key(String accountId, String providerId) { return accountId + "/" + providerId; }

        @Override
        public Optional<CloudResource> findByAccountAndProviderId(String accountId, String providerResourceId) {
            return Optional.ofNullable(store.get(key(accountId, providerResourceId)));
        }

        @Override
        public Optional<CloudResource> findById(Long id) {
            return store.values().stream().filter(r -> id.equals(r.getId())).findFirst();
        }

        @Override
        public List<CloudResource> findAll() { return List.copyOf(store.values()); }

        @Override
        public PageResult<CloudResource> search(ResourceFilter filter, int page, int size) {
            List<CloudResource> all = findAll();
            return PageResult.of(all, all.size(), page, size);
        }

        @Override
        public List<CloudResource> findExpiring(LocalDate today, int days) {
            return findAll().stream().filter(r -> r.isExpiringWithin(today, days)).toList();
        }

        @Override
        public void save(CloudResource resource) {
            if (resource.getId() == null) {
                resource.setId(++seq);
            }
            store.put(key(resource.getAccountId(), resource.getProviderResourceId()), resource);
        }

        @Override
        public void delete(CloudResource resource) {
            store.remove(key(resource.getAccountId(), resource.getProviderResourceId()));
        }
    }

    /** 直通幂等端口：直接执行任务（不锁）。 */
    private static class PassThroughIdempotency implements SyncIdempotencyPort {
        @Override
        public boolean tryRun(String key, Duration ttl, Supplier<Integer> task) {
            task.get();
            return true;
        }
    }

    /** 模拟"已被别的实例占用锁"的幂等端口。 */
    private static class BusyIdempotency implements SyncIdempotencyPort {
        @Override
        public boolean tryRun(String key, Duration ttl, Supplier<Integer> task) {
            return false;
        }
    }

    private CloudResourceSnapshot snapshot(String providerId, LocalDate expireDate) {
        return new CloudResourceSnapshot("acc-1", providerId, "name-" + providerId,
                ResourceType.ECS, "cn-hangzhou", "ecs.small", Money.of("100"), expireDate, Map.of("k", "v"));
    }

    private CloudProviderPort port(CloudResourceSnapshot... snapshots) {
        return new CloudProviderPort() {
            @Override
            public List<CloudResourceSnapshot> listResources(String accountId) { return List.of(snapshots); }

            @Override
            public void executeLifecycleAction(LifecycleAction action) { }

            @Override
            public CloudActionReceipt executeResourceLifecycle(String resourceRef, ActionType type) {
                return new CloudActionReceipt("MOCK-" + type + "-1", "ok");
            }
        };
    }

    @Test
    void syncTwiceIsIdempotent() {
        InMemoryRepository repository = new InMemoryRepository();
        ResourceSyncAppService service = new ResourceSyncAppService(
                port(snapshot("i-1", null)), repository, new RecordingTagRepository(), new PassThroughIdempotency());

        assertEquals(1, service.syncAccount("acc-1"));
        assertEquals(1, service.syncAccount("acc-1"));

        assertEquals(1, repository.findAll().size());
    }

    @Test
    void skippedWhenLockHeld() {
        InMemoryRepository repository = new InMemoryRepository();
        ResourceSyncAppService service = new ResourceSyncAppService(
                port(snapshot("i-1", null)), repository, new RecordingTagRepository(), new BusyIdempotency());

        assertEquals(-1, service.syncAccount("acc-1"));
        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void idempotencyKeyPassedToPort() {
        List<String> keys = new ArrayList<>();
        SyncIdempotencyPort port = new SyncIdempotencyPort() {
            @Override
            public boolean tryRun(String key, Duration ttl, Supplier<Integer> task) {
                keys.add(key);
                task.get();
                return true;
            }
        };
        new ResourceSyncAppService(port(snapshot("i-1", null)), new InMemoryRepository(), new RecordingTagRepository(), port).syncAccount("acc-1");

        assertEquals(List.of("camp:sync:acc-1"), keys);
    }

    @Test
    void resyncWithoutOwnershipKeepsManualAssignment() {
        InMemoryRepository repository = new InMemoryRepository();
        // 首次同步：快照带归属 → 直接落到资源上
        ResourceSyncAppService service = new ResourceSyncAppService(
                port(new CloudResourceSnapshot("acc-1", "i-3", "n", ResourceType.ECS, "r", "s",
                        Money.of("100"), null, Map.of(), "p1", "prod", "alice")),
                repository, new RecordingTagRepository(), new PassThroughIdempotency());
        service.syncAccount("acc-1");
        CloudResource synced = repository.findAll().get(0);
        assertEquals("p1", synced.getProject());
        assertEquals("alice", synced.getOwner());

        // 再次同步：快照无归属（云厂商侧不提供）→ 不覆盖人工归属
        service = new ResourceSyncAppService(
                port(snapshot("i-3", null)), repository, new RecordingTagRepository(), new PassThroughIdempotency());
        service.syncAccount("acc-1");
        assertEquals("p1", repository.findAll().get(0).getProject());
        assertEquals("alice", repository.findAll().get(0).getOwner());
    }

    @Test
    void expiryReminderNotifiesOwner() {
        List<String> receivers = new ArrayList<>();
        NotifyPort notifyPort = (template, receiver, vars) -> receivers.add(receiver);

        InMemoryRepository repository = new InMemoryRepository();
        LocalDate soon = LocalDate.now().plusDays(3);
        new ResourceSyncAppService(port(snapshot("i-2", soon)), repository, new RecordingTagRepository(), new PassThroughIdempotency())
                .syncAccount("acc-1");
        repository.findAll().get(0).assignTo("p", "prod", "alice");

        ResourceAppService appService = new ResourceAppService(repository, new NoopTagRepository(), notifyPort);
        assertEquals(1, appService.remindExpiring());
        assertEquals(List.of("alice"), receivers);
    }

    @Test
    void syncWritesTagsIntoTagTable() {
        RecordingTagRepository tagRepository = new RecordingTagRepository();
        InMemoryRepository repository = new InMemoryRepository();
        CloudResourceSnapshot snap = new CloudResourceSnapshot("acc-1", "i-4", "n", ResourceType.ECS,
                "cn-hangzhou", "ecs.small", Money.of("100"), null, Map.of("env", "prod", "team", "order"));
        new ResourceSyncAppService(port(snap), repository, tagRepository, new PassThroughIdempotency())
                .syncAccount("acc-1");

        CloudResource saved = repository.findAll().get(0);
        assertEquals(Map.of("env", "prod", "team", "order"), tagRepository.tagsFor(saved.getId()));
    }

    @Test
    void resyncOverwritesStaleTagRows() {
        RecordingTagRepository tagRepository = new RecordingTagRepository();
        InMemoryRepository repository = new InMemoryRepository();
        CloudResourceSnapshot first = new CloudResourceSnapshot("acc-1", "i-5", "n", ResourceType.ECS,
                "cn-hangzhou", "ecs.small", Money.of("100"), null, Map.of("env", "prod", "old", "x"));
        new ResourceSyncAppService(port(first), repository, tagRepository, new PassThroughIdempotency())
                .syncAccount("acc-1");
        CloudResourceSnapshot second = new CloudResourceSnapshot("acc-1", "i-5", "n", ResourceType.ECS,
                "cn-hangzhou", "ecs.small", Money.of("100"), null, Map.of("env", "staging"));
        new ResourceSyncAppService(port(second), repository, tagRepository, new PassThroughIdempotency())
                .syncAccount("acc-1");

        CloudResource saved = repository.findAll().get(0);
        assertEquals(Map.of("env", "staging"), tagRepository.tagsFor(saved.getId()),
                "再次同步应覆盖旧标签而非累积");
    }

    /** 内存标签表：按 resourceId 存 key→value，覆盖式写入语义。 */
    private static class RecordingTagRepository implements ResourceTagRepository {
        private final Map<Long, Map<String, String>> store = new HashMap<>();

        Map<String, String> tagsFor(Long resourceId) {
            return Map.copyOf(store.getOrDefault(resourceId, Map.of()));
        }

        @Override public List<com.camp.resource.domain.model.ResourceTag> findByResourceId(Long resourceId) {
            return store.getOrDefault(resourceId, Map.of()).entrySet().stream()
                    .map(e -> new com.camp.resource.domain.model.ResourceTag(e.getKey(), e.getValue())).toList();
        }
        @Override public void save(Long resourceId, com.camp.resource.domain.model.ResourceTag tag) {
            store.computeIfAbsent(resourceId, k -> new HashMap<>()).put(tag.key(), tag.value());
        }
        @Override public void deleteByKey(Long resourceId, String key) {
            store.getOrDefault(resourceId, Map.of()).remove(key);
        }
        @Override public void deleteAll(Long resourceId) { store.remove(resourceId); }
        @Override public void saveBatch(List<Long> resourceIds, com.camp.resource.domain.model.ResourceTag tag) {
            resourceIds.forEach(id -> save(id, tag));
        }
        @Override public Map<String, Long> countByKey() { return Map.of(); }
        @Override public Map<String, Map<String, Long>> countByKeyValue() { return Map.of(); }
    }

    /** 不关心标签表时的占位实现。 */
    private static class NoopTagRepository implements ResourceTagRepository {
        @Override public List<com.camp.resource.domain.model.ResourceTag> findByResourceId(Long resourceId) { return List.of(); }
        @Override public void save(Long resourceId, com.camp.resource.domain.model.ResourceTag tag) { }
        @Override public void deleteByKey(Long resourceId, String key) { }
        @Override public void deleteAll(Long resourceId) { }
        @Override public void saveBatch(List<Long> resourceIds, com.camp.resource.domain.model.ResourceTag tag) { }
        @Override public Map<String, Long> countByKey() { return Map.of(); }
        @Override public Map<String, Map<String, Long>> countByKeyValue() { return Map.of(); }
    }
}
