package com.camp.resource.infrastructure.persistence;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.shared.model.Money;
import com.camp.shared.port.CloudResourceSnapshot;
import com.camp.shared.port.ResourceType;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** MyBatis 仓储适配器：PO(Map) 与领域对象互转。 */
@Repository
public class CloudResourceRepositoryImpl implements CloudResourceRepository {

    private final CloudResourceMapper mapper;

    public CloudResourceRepositoryImpl(CloudResourceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<CloudResource> findByAccountAndProviderId(String accountId, String providerResourceId) {
        Map<String, Object> row = mapper.selectByKey(Map.of(
                "accountId", accountId, "providerResourceId", providerResourceId));
        return Optional.ofNullable(row).map(this::toDomain);
    }

    @Override
    public List<CloudResource> findAll() {
        return mapper.selectAll().stream().map(this::toDomain).toList();
    }

    @Override
    public void save(CloudResource resource) {
        Map<String, Object> params = new HashMap<>();
        params.put("accountId", resource.getAccountId());
        params.put("providerResourceId", resource.getProviderResourceId());
        params.put("name", resource.getName());
        params.put("resourceType", resource.getResourceType());
        params.put("region", resource.getRegion());
        params.put("spec", resource.getSpec());
        params.put("project", resource.getProject());
        params.put("environment", resource.getEnvironment());
        params.put("owner", resource.getOwner());
        params.put("monthlyCost", resource.getMonthlyCost() == null ? null : resource.getMonthlyCost().amount());
        params.put("expireDate", resource.getExpireDate());
        params.put("tagsJson", toTagsJson(resource.getTags()));
        params.put("status", resource.getStatus().name());
        mapper.upsert(params);
    }

    private CloudResource toDomain(Map<String, Object> row) {
        CloudResourceSnapshot snapshot = new CloudResourceSnapshot(
                (String) row.get("account_id"),
                (String) row.get("provider_resource_id"),
                (String) row.get("name"),
                ResourceType.valueOf((String) row.get("resource_type")),
                (String) row.get("region"),
                (String) row.get("spec"),
                row.get("monthly_cost") == null ? Money.ZERO : Money.of(row.get("monthly_cost").toString()),
                toLocalDate(row.get("expire_date")),
                fromTagsJson((String) row.get("tags_json")));
        CloudResource resource = CloudResource.register(snapshot);
        resource.setId(((Number) row.get("id")).longValue());
        resource.assignTo((String) row.get("project"), (String) row.get("environment"), (String) row.get("owner"));
        resource.transitTo(com.camp.resource.domain.model.ResourceStatus.valueOf((String) row.get("status")));
        return resource;
    }

    private LocalDate toLocalDate(Object value) {
        if (value == null) return null;
        return value instanceof LocalDate d ? d : LocalDate.parse(value.toString());
    }

    /** 简单序列化：k1=v1;k2=v2，M2 引入 Jackson 后可替换为 JSON 列。 */
    private String toTagsJson(Map<String, String> tags) {
        return tags.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue())
                .reduce((a, b) -> a + ";" + b).orElse("");
    }

    private Map<String, String> fromTagsJson(String text) {
        Map<String, String> tags = new HashMap<>();
        if (text == null || text.isBlank()) return tags;
        for (String pair : text.split(";")) {
            int idx = pair.indexOf('=');
            if (idx > 0) tags.put(pair.substring(0, idx), pair.substring(idx + 1));
        }
        return tags;
    }
}
