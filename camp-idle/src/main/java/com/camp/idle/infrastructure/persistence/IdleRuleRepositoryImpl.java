package com.camp.idle.infrastructure.persistence;

import com.camp.idle.domain.model.IdleRule;
import com.camp.idle.domain.repository.IdleRuleRepository;
import com.camp.shared.port.ResourceType;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** MyBatis 仓储适配器：idle_rule 表。resource_type 列以 'ALL' 表示适用于全部资源类型。 */
@Repository
public class IdleRuleRepositoryImpl implements IdleRuleRepository {

    private static final String ALL_TYPES = "ALL";

    private final IdleRuleMapper mapper;

    public IdleRuleRepositoryImpl(IdleRuleMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<IdleRule> findAll() {
        return mapper.selectAll().stream().map(this::toDomain).toList();
    }

    @Override
    public List<IdleRule> findEnabled() {
        return mapper.selectEnabled().stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<IdleRule> findById(Long id) {
        return Optional.ofNullable(mapper.selectById(id)).map(this::toDomain);
    }

    @Override
    public void save(IdleRule rule) {
        Map<String, Object> params = toParams(rule);
        if (rule.getId() == null) {
            mapper.insert(params);
            rule.setId(((Number) params.get("id")).longValue());
        } else {
            mapper.update(params);
        }
    }

    @Override
    public void delete(Long id) {
        mapper.deleteById(id);
    }

    private Map<String, Object> toParams(IdleRule rule) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", rule.getId());
        params.put("name", rule.getName());
        params.put("resourceType", rule.getResourceType() == null ? ALL_TYPES : rule.getResourceType().name());
        params.put("consecutiveDays", rule.getConsecutiveDays());
        params.put("cpuThresholdPercent", rule.getCpuThresholdPercent());
        params.put("connectionThreshold", rule.getConnectionThreshold());
        params.put("enabled", rule.isEnabled() ? 1 : 0);
        return params;
    }

    private IdleRule toDomain(Map<String, Object> row) {
        String type = (String) row.get("resource_type");
        ResourceType resourceType = (type == null || ALL_TYPES.equals(type)) ? null : ResourceType.valueOf(type);
        return new IdleRule(
                ((Number) row.get("id")).longValue(),
                (String) row.get("name"),
                resourceType,
                ((Number) row.get("consecutive_days")).intValue(),
                ((Number) row.get("cpu_threshold_percent")).doubleValue(),
                ((Number) row.get("connection_threshold")).intValue(),
                toBoolean(row.get("enabled")));
    }

    private boolean toBoolean(Object value) {
        if (value instanceof Boolean b) return b;
        if (value instanceof Number n) return n.intValue() != 0;
        return "1".equals(String.valueOf(value));
    }
}
