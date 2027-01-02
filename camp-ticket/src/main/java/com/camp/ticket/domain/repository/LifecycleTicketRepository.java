package com.camp.ticket.domain.repository;

import com.camp.ticket.domain.model.LifecycleTicket;
import com.camp.ticket.domain.model.TicketFilter;

import java.util.List;
import java.util.Optional;

public interface LifecycleTicketRepository {

    Optional<LifecycleTicket> findById(Long id);

    /** 列表查询：按筛选条件过滤，新建在前。 */
    List<LifecycleTicket> search(TicketFilter filter);

    void save(LifecycleTicket ticket);

    void delete(Long id);
}
