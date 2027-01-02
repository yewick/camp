package com.camp.resource.infrastructure.persistence;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.PageResult;
import com.camp.resource.domain.model.ResourceFilter;
import com.camp.resource.domain.model.ResourceStatus;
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
    public Optional<CloudResource> findById(Long id) {
        return Optional.ofNullable(mapper.selectById(id)).map(this::toDomain);
    }

    @Override
    public List<CloudResource> findAll() {
        return mapper.selectAll().stream().map(this::toDomain).toList();
    }

    @Override
    public PageResult<CloudResource> search(ResourceFilter filter, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 200);
        Map<String, Object> params = new HashMap<>();
        if (filter != null) {
            params.put("accountId", filter.accountId());
            params.put("project", filter.project());
            params.put("environment", filter.environment());
            params.put("type", filter.type() == null ? null : filter.type().name());
            params.put("status", filter.status());
            params.put("tagKey", filter.tagKey());
            params.put("tagValue", filter.tagValue());
            params.put("keyword", filter.keyword());
        }
        params.put("size", safeSize);
        params.put("offset", (long) (safePage - 1) * safeSize);
        long total = mapper.countSearch(params);
        List<CloudResource> items = mapper.search(params).stream().map(this::toDomain).toList();
        return PageResult.of(items, total, safePage, safeSize);
    }

    @Override
    public List<CloudResource> findExpiring(LocalDate today, int days) {
        return mapper.selectAll().stream()
                .map(this::toDomain)
                .filter(r -> r.getStatus() != ResourceStatus.RELEASED)
                .filter(r -> r.isExpiringWithin(today, days))
                .toList();
    }

    @Override
    public void save(CloudResource resource) {
        Map<String, Object> params = toParams(resource);
        if (resource.getId() == null) {
            mapper.upsert(params);
            if (resource.getId() == null) {
                // ON DUPLICATE KEY UPDATE 命中已有行时不回填主键，按唯一键回查
                findByAccountAndProviderId(resource.getAccountId(), resource.getProviderResourceId())
                        .ifPresent(existing -> resource.setId(existing.getId()));
            }
        } else {
            params.put("id", resource.getId());
            mapper.update(params);
        }
    }

    @Override
    public void delete(CloudResource resource) {
        mapper.deleteById(resource.getId());
    }

    private Map<String, Object> toParams(CloudResource resource) {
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
        return params;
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
                fromTagsJson((String) row.get("tags_json")),
                (String) row.get("project"),
                (String) row.get("environment"),
                (String) row.get("owner"));
        CloudResource resource = CloudResource.register(snapshot);
        resource.setId(((Number) row.get("id")).longValue());
        ResourceStatus status = ResourceStatus.valueOf((String) row.get("status"));
        restoreStatus(resource, status);
        return resource;
    }

    /** 状态机：还原历史状态时按合法路径逐级转移（RUNNING 直达 PENDING_CONFIRM 等不合法路径）。 */
    private void restoreStatus(CloudResource resource, ResourceStatus target) {
        switch (target) {
            case SUSPECTED_IDLE -> resource.transitTo(ResourceStatus.SUSPECTED_IDLE);
            case PENDING_CONFIRM -> {
                resource.transitTo(ResourceStatus.SUSPECTED_IDLE);
                resource.transitTo(ResourceStatus.PENDING_CONFIRM);
            }
            case RELEASED -> resource.transitTo(ResourceStatus.RELEASED);
            default -> { }
        }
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
