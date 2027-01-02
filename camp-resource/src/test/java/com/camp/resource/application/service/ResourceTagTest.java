package com.camp.resource.application.service;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.PageResult;
import com.camp.resource.domain.model.ResourceFilter;
import com.camp.resource.domain.model.ResourceTag;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.resource.domain.repository.ResourceTagRepository;
import com.camp.shared.model.Money;
import com.camp.shared.port.CloudResourceSnapshot;
import com.camp.shared.port.ResourceType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResourceTagTest {

    private final Map<Long, CloudResource> resources = new HashMap<>();
    private final Map<Long, Map<String, String>> tags = new HashMap<>();
    private long seq = 0;

    private final CloudResourceRepository repo = new CloudResourceRepository() {
        @Override
        public Optional<CloudResource> findByAccountAndProviderId(String accountId, String providerResourceId) {
            return resources.values().stream()
                    .filter(r -> r.getAccountId().equals(accountId) && r.getProviderResourceId().equals(providerResourceId))
                    .findFirst();
        }

        @Override
        public Optional<CloudResource> findById(Long id) { return Optional.ofNullable(resources.get(id)); }

        @Override
        public List<CloudResource> findAll() { return List.copyOf(resources.values()); }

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
            resources.put(resource.getId(), resource);
        }

        @Override
        public void delete(CloudResource resource) { resources.remove(resource.getId()); }
    };

    private final ResourceTagRepository tagRepo = new ResourceTagRepository() {
        @Override
        public List<ResourceTag> findByResourceId(Long resourceId) {
            return tags.getOrDefault(resourceId, Map.of()).entrySet().stream()
                    .map(e -> new ResourceTag(e.getKey(), e.getValue())).toList();
        }

        @Override
        public void save(Long resourceId, ResourceTag tag) {
            tags.computeIfAbsent(resourceId, k -> new LinkedHashMap<>()).put(tag.key(), tag.value());
        }

        @Override
        public void deleteByKey(Long resourceId, String key) {
            tags.getOrDefault(resourceId, new HashMap<>()).remove(key);
        }

        @Override
        public void deleteAll(Long resourceId) { tags.remove(resourceId); }

        @Override
        public void saveBatch(List<Long> resourceIds, ResourceTag tag) {
            for (Long id : resourceIds) save(id, tag);
        }

        @Override
        public Map<String, Long> countByKey() {
            Map<String, Long> result = new LinkedHashMap<>();
            for (Map<String, String> r : tags.values()) {
                for (String k : r.keySet()) result.merge(k, 1L, Long::sum);
            }
            return result;
        }

        @Override
        public Map<String, Map<String, Long>> countByKeyValue() {
            Map<String, Map<String, Long>> result = new LinkedHashMap<>();
            for (Map<String, String> r : tags.values()) {
                r.forEach((k, v) -> result.computeIfAbsent(k, x -> new LinkedHashMap<>()).merge(v, 1L, Long::sum));
            }
            return result;
        }
    };

    private final ResourceAppService service = new ResourceAppService(repo, tagRepo, (t, r, v) -> { });

    private CloudResource register(String providerId) {
        return service.register("acc-1", providerId, "res-" + providerId, ResourceType.ECS, "r", "s",
                Money.ZERO, null, "p1", "prod", "alice", Map.of("env", "prod"));
    }

    @Test
    void registerSyncsTagsToTagTable() {
        CloudResource r = register("i-1");
        assertEquals(List.of(new ResourceTag("env", "prod")), tagRepo.findByResourceId(r.getId()));
    }

    @Test
    void putTagOverwritesSameKey() {
        CloudResource r = register("i-1");
        service.putTag(r.getId(), "env", "staging");
        service.putTag(r.getId(), "team", "order");

        assertEquals("staging", r.getTags().get("env"));
        assertEquals(Map.of("env", "staging", "team", "order"), tags.get(r.getId()));
        assertEquals(2, tags.get(r.getId()).size());
    }

    @Test
    void removeTagIsIdempotent() {
        CloudResource r = register("i-1");
        service.putTag(r.getId(), "team", "order");
        service.removeTag(r.getId(), "team");
        service.removeTag(r.getId(), "not-exist");

        assertFalse(r.getTags().containsKey("team"));
        assertTrue(tagRepo.findByResourceId(r.getId()).stream().noneMatch(t -> t.key().equals("team")));
    }

    @Test
    void statsAggregateAcrossResources() {
        CloudResource a = register("i-1");
        CloudResource b = service.register("acc-1", "i-2", "res-i-2", ResourceType.RDS, "r", "s",
                Money.ZERO, null, "p1", "prod", "alice", Map.of("env", "prod", "team", "order"));
        CloudResource c = service.register("acc-1", "i-3", "res-i-3", ResourceType.ECS, "r", "s",
                Money.ZERO, null, "p2", "staging", "bob", Map.of("env", "staging"));
        service.putTag(a.getId(), "team", "order");
        service.putTag(b.getId(), "costCenter", "cc-1");

        Map<String, Long> byKey = service.tagKeyStats();
        assertEquals(3L, byKey.get("env"));
        assertEquals(2L, byKey.get("team"));
        assertEquals(1L, byKey.get("costCenter"));
        assertEquals(Map.of("prod", 2L, "staging", 1L), service.tagKeyValueStats().get("env"));
    }

    @Test
    void deleteResourceCleansTags() {
        CloudResource r = register("i-1");
        service.delete(r.getId());
        assertTrue(tagRepo.findByResourceId(r.getId()).isEmpty());
        assertTrue(resources.isEmpty());
    }

    @Test
    void tagObjectRejectsBlankKey() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new ResourceTag(" ", "v"));
    }
}
