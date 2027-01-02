package com.camp.ticket.infrastructure.persistence;

import com.camp.shared.port.TicketType;
import com.camp.ticket.domain.model.LifecycleTicket;
import com.camp.ticket.domain.model.TicketAction;
import com.camp.ticket.domain.model.TicketFilter;
import com.camp.ticket.domain.model.TicketStatus;
import com.camp.ticket.domain.repository.LifecycleTicketRepository;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 工单 MyBatis 仓储适配器：PO(Map) 与领域对象互转。
 * 流水增量追加：新流水在聚合里 at 为 null，保存时只追加 {@code pendingActions()}，落库后回填时间并推进计数，
 * 已落库的流水不会重复写入。
 */
@Repository
public class LifecycleTicketRepositoryImpl implements LifecycleTicketRepository {

    private final LifecycleTicketMapper mapper;

    public LifecycleTicketRepositoryImpl(LifecycleTicketMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<LifecycleTicket> findById(Long id) {
        Map<String, Object> row = mapper.selectById(id);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(toTicket(row));
    }

    @Override
    public List<LifecycleTicket> search(TicketFilter filter) {
        Map<String, Object> params = new HashMap<>();
        params.put("status", filter.status() == null ? null : filter.status().name());
        params.put("type", filter.type() == null ? null : filter.type().name());
        params.put("applicant", filter.applicant());
        params.put("resourceId", filter.resourceId());
        return mapper.search(params).stream().map(this::toTicket).toList();
    }

    @Override
    public void save(LifecycleTicket ticket) {
        if (ticket.getId() == null) {
            Map<String, Object> params = new HashMap<>();
            params.put("type", ticket.getType().name());
            params.put("applicant", ticket.getApplicant());
            params.put("resourceId", ticket.getResourceId());
            params.put("reason", ticket.getReason());
            params.put("status", ticket.getStatus().name());
            params.put("createdAt", Timestamp.from(ticket.getCreatedAt()));
            mapper.insert(params);
            ticket.setId(((Number) params.get("id")).longValue());
        } else {
            Map<String, Object> params = new HashMap<>();
            params.put("id", ticket.getId());
            params.put("status", ticket.getStatus().name());
            params.put("reason", ticket.getReason());
            mapper.update(params);
        }
        appendNewActions(ticket);
    }

    @Override
    public void delete(Long id) {
        mapper.deleteActionsByTicketId(id);
        mapper.deleteById(id);
    }

    private void appendNewActions(LifecycleTicket ticket) {
        List<TicketAction> pending = ticket.pendingActions();
        for (TicketAction action : pending) {
            Map<String, Object> params = new HashMap<>();
            params.put("ticketId", ticket.getId());
            params.put("fromStatus", action.from().name());
            params.put("toStatus", action.to().name());
            params.put("operator", action.operator());
            params.put("comment", action.comment());
            params.put("actedAt", Timestamp.from(Instant.now()));
            params.put("externalRef", action.externalRef());
            mapper.insertAction(params);
        }
        if (!pending.isEmpty()) {
            ticket.markActionsPersisted(pending.size());
        }
    }

    private LifecycleTicket toTicket(Map<String, Object> row) {
        Long id = ((Number) row.get("id")).longValue();
        TicketType type = TicketType.valueOf((String) row.get("type"));
        LifecycleTicket ticket = new LifecycleTicket(
                type, (String) row.get("applicant"), (String) row.get("resource_id"), (String) row.get("reason"));
        ticket.setId(id);
        ticket.restoreStatus(TicketStatus.valueOf((String) row.get("status")));
        ticket.restoreCreatedAt(toInstant(row.get("created_at")));
        for (Map<String, Object> action : mapper.selectActionsByTicketId(id)) {
            ticket.restoreAction(new TicketAction(
                    TicketStatus.valueOf((String) action.get("from_status")),
                    TicketStatus.valueOf((String) action.get("to_status")),
                    (String) action.get("operator"),
                    (String) action.get("comment"),
                    toInstant(action.get("acted_at")),
                    (String) action.get("external_ref")));
        }
        return ticket;
    }

    private static Instant toInstant(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toInstant();
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        return Instant.now();
    }
}
