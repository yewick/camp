package com.camp.ticket.domain.repository;

import com.camp.ticket.domain.model.LifecycleTicket;

import java.util.Optional;

public interface LifecycleTicketRepository {

    Optional<LifecycleTicket> findById(Long id);

    void save(LifecycleTicket ticket);
}
