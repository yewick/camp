package com.camp.ticket.infrastructure.persistence;

import com.camp.ticket.domain.model.LifecycleTicket;
import com.camp.ticket.domain.model.TicketAction;
import com.camp.ticket.domain.model.TicketStatus;
import com.camp.ticket.domain.repository.LifecycleTicketRepository;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 工单 MyBatis 仓储适配器：PO(Map) 与领域对象互转。 */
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
        LifecycleTicket ticket = new LifecycleTicket(
                (String) row.get("applicant"), (String) row.get("resource_id"));
        ticket.setId(((Number) row.get("id")).longValue());
        ticket.restoreStatus(TicketStatus.valueOf((String) row.get("status")));
        for (Map<String, Object> action : mapper.selectActionsByTicketId(id)) {
            ticket.restoreAction(new TicketAction(
                    TicketStatus.valueOf((String) action.get("from_status")),
                    TicketStatus.valueOf((String) action.get("to_status")),
                    (String) action.get("operator"),
                    (String) action.get("comment"),
                    toInstant(action.get("acted_at"))));
        }
        return Optional.of(ticket);
    }

    @Override
    public void save(LifecycleTicket ticket) {
        if (ticket.getId() == null) {
            Map<String, Object> params = new HashMap<>();
            params.put("applicant", ticket.getApplicant());
            params.put("resourceId", ticket.getResourceId());
            params.put("status", ticket.getStatus().name());
            mapper.insert(params);
            ticket.setId(((Number) params.get("id")).longValue());
            persistActions(ticket, Set.of());
        } else {
            mapper.updateStatus(Map.of("id", ticket.getId(), "status", ticket.getStatus().name()));
            persistActions(ticket, existingActionKeys(ticket.getId()));
        }
    }

    private void persistActions(LifecycleTicket ticket, Set<String> persisted) {
        List<TicketAction> actions = ticket.getActions();
        for (int i = 0; i < actions.size(); i++) {
            if (persisted.contains(actionKey(i, actions.get(i)))) {
                continue;
            }
            TicketAction action = actions.get(i);
            Map<String, Object> params = new HashMap<>();
            params.put("ticketId", ticket.getId());
            params.put("fromStatus", action.from().name());
            params.put("toStatus", action.to().name());
            params.put("operator", action.operator());
            params.put("comment", action.comment());
            params.put("actedAt", Timestamp.from(action.at()));
            mapper.insertAction(params);
        }
    }

    private Set<String> existingActionKeys(Long ticketId) {
        Set<String> keys = new HashSet<>();
        List<Map<String, Object>> rows = mapper.selectActionsByTicketId(ticketId);
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = rows.get(i);
            keys.add(actionKey(i, new TicketAction(
                    TicketStatus.valueOf((String) row.get("from_status")),
                    TicketStatus.valueOf((String) row.get("to_status")),
                    (String) row.get("operator"),
                    (String) row.get("comment"),
                    toInstant(row.get("acted_at")))));
        }
        return keys;
    }

    private static String actionKey(int index, TicketAction action) {
        return index + "|" + action.from() + "|" + action.to() + "|"
                + action.operator() + "|" + action.comment() + "|" + action.at();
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
