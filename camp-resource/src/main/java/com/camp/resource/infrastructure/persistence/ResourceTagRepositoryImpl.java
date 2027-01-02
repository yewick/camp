package com.camp.resource.infrastructure.persistence;

import com.camp.resource.domain.model.ResourceTag;
import com.camp.resource.domain.repository.ResourceTagRepository;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 独立标签表 resource_tag 的 MyBatis 适配器。 */
@Repository
public class ResourceTagRepositoryImpl implements ResourceTagRepository {

    private final ResourceTagMapper mapper;

    public ResourceTagRepositoryImpl(ResourceTagMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<ResourceTag> findByResourceId(Long resourceId) {
        return mapper.selectByResourceId(resourceId).stream()
                .map(r -> new ResourceTag((String) r.get("tag_key"), (String) r.get("tag_value")))
                .toList();
    }

    @Override
    public void save(Long resourceId, ResourceTag tag) {
        mapper.upsert(Map.of("resourceId", resourceId, "tagKey", tag.key(), "tagValue", tag.value()));
    }

    @Override
    public void deleteByKey(Long resourceId, String key) {
        mapper.deleteByKey(Map.of("resourceId", resourceId, "tagKey", key));
    }

    @Override
    public void deleteAll(Long resourceId) {
        mapper.deleteAll(resourceId);
    }

    @Override
    public void saveBatch(List<Long> resourceIds, ResourceTag tag) {
        for (Long id : resourceIds) {
            save(id, tag);
        }
    }

    @Override
    public Map<String, Long> countByKey() {
        Map<String, Long> result = new LinkedHashMap<>();
        for (Map<String, Object> row : mapper.countByKey()) {
            result.put((String) row.get("tag_key"), ((Number) row.get("cnt")).longValue());
        }
        return result;
    }

    @Override
    public Map<String, Map<String, Long>> countByKeyValue() {
        Map<String, Map<String, Long>> result = new LinkedHashMap<>();
        for (Map<String, Object> row : mapper.countByKeyValue()) {
            result.computeIfAbsent((String) row.get("tag_key"), k -> new LinkedHashMap<>())
                    .put((String) row.get("tag_value"), ((Number) row.get("cnt")).longValue());
        }
        return result;
    }
}
