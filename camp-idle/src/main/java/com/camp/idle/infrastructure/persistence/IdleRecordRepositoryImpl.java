package com.camp.idle.infrastructure.persistence;

import com.camp.idle.domain.model.DailyMetric;
import com.camp.idle.domain.model.IdleRecord;
import com.camp.idle.domain.model.IdleRule;
import com.camp.idle.domain.repository.IdleRecordRepository;
import com.camp.shared.port.ResourceType;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** MyBatis 仓储适配器：idle_record 表，指标快照与命中规则阈值以 JSON 存 metrics_json 以便追溯。 */
@Repository
public class IdleRecordRepositoryImpl implements IdleRecordRepository {

    private final IdleRecordMapper mapper;
    private final ObjectMapper objectMapper;

    public IdleRecordRepositoryImpl(IdleRecordMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public IdleRecord save(IdleRecord record) {
        Map<String, Object> params = new HashMap<>();
        params.put("accountId", record.accountId());
        params.put("providerResourceId", record.providerResourceId());
        params.put("resourceName", record.resourceName());
        params.put("ruleId", record.ruleId());
        params.put("ruleName", record.ruleName());
        params.put("metricsJson", toJson(record));
        params.put("detectedOn", record.detectedOn());
        mapper.insert(params);
        long id = ((Number) params.get("id")).longValue();
        return new IdleRecord(id, record.ruleId(), record.ruleName(), record.accountId(),
                record.providerResourceId(), record.resourceName(), record.matchedRule(),
                record.metricsSnapshot(), record.detectedOn());
    }

    @Override
    public Optional<IdleRecord> findById(Long id) {
        return Optional.ofNullable(mapper.selectById(id)).map(this::toDomain);
    }

    @Override
    public List<IdleRecord> search(String accountId, String providerResourceId, LocalDate detectedOn) {
        Map<String, Object> params = new HashMap<>();
        params.put("accountId", accountId);
        params.put("providerResourceId", providerResourceId);
        params.put("detectedOn", detectedOn);
        return mapper.search(params).stream().map(this::toDomain).toList();
    }

    private IdleRecord toDomain(Map<String, Object> row) {
        long id = ((Number) row.get("id")).longValue();
        Long ruleId = row.get("rule_id") == null ? null : ((Number) row.get("rule_id")).longValue();
        String ruleName = (String) row.get("rule_name");
        Snapshot snapshot = fromJson((String) row.get("metrics_json"));
        IdleRule matchedRule = snapshot.rule() != null
                ? toRule(snapshot.rule())
                : new IdleRule(ruleId, ruleName == null ? "unknown" : ruleName, null, 1, 0, 0, true);
        return new IdleRecord(id, ruleId, ruleName,
                (String) row.get("account_id"), (String) row.get("provider_resource_id"),
                (String) row.get("resource_name"), matchedRule,
                snapshot.metrics() == null ? List.of() : snapshot.metrics(),
                toLocalDate(row.get("detected_on")));
    }

    private String toJson(IdleRecord record) {
        IdleRule r = record.matchedRule();
        RuleSnapshot rule = r == null ? null : new RuleSnapshot(r.getName(),
                r.getResourceType() == null ? null : r.getResourceType().name(),
                r.getConsecutiveDays(), r.getCpuThresholdPercent(), r.getConnectionThreshold());
        Snapshot snapshot = new Snapshot(rule, record.metricsSnapshot() == null ? List.of() : record.metricsSnapshot());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("闲置指标快照序列化失败", e);
        }
    }

    private Snapshot fromJson(String json) {
        if (json == null || json.isBlank()) {
            return new Snapshot(null, List.of());
        }
        try {
            return objectMapper.readValue(json, Snapshot.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("闲置指标快照反序列化失败", e);
        }
    }

    private IdleRule toRule(RuleSnapshot r) {
        ResourceType type = r.resourceType() == null ? null : ResourceType.valueOf(r.resourceType());
        return new IdleRule(null, r.name(), type, r.consecutiveDays(), r.cpuThresholdPercent(),
                r.connectionThreshold(), true);
    }

    private LocalDate toLocalDate(Object value) {
        if (value == null) return null;
        return value instanceof LocalDate d ? d : LocalDate.parse(value.toString());
    }

    /** metrics_json 结构。 */
    record Snapshot(RuleSnapshot rule, List<DailyMetric> metrics) {
    }

    record RuleSnapshot(String name, String resourceType, int consecutiveDays,
                        double cpuThresholdPercent, int connectionThreshold) {
    }
}
